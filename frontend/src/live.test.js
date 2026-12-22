import { describe, it, expect, vi } from "vitest";
import { mergeBalls, syncManualDelivery, useLive } from "./live";
import { match } from "./api";

vi.mock("./api", () => ({ match: vi.fn() }));
vi.mock("idb-keyval", () => ({
  get: vi.fn(),
  set: vi.fn().mockResolvedValue(undefined),
}));

describe("ball sequence reducer", () => {
  it("deduplicates and orders reconnect deliveries", () => {
    expect(
      mergeBalls(
        [{ seq: 2 }, { seq: 3 }],
        [{ seq: 1 }, { seq: 3 }, { seq: 4 }],
      ).map((x) => x.seq),
    ).toEqual([1, 2, 3, 4]);
  });

  it("renders a committed manual delivery immediately and reconciles gaps exactly once", async () => {
    const ball1 = {
      seq: 1,
      matchCycle: 1,
      innings: 1,
      totalRuns: 1,
      totalWickets: 0,
      runs: 1,
      batterRuns: 1,
      overs: "0.1",
      runRate: 6,
    };
    const ball2 = {
      ...ball1,
      seq: 2,
      totalRuns: 1,
      runs: 0,
      batterRuns: 0,
      overs: "0.2",
      runRate: 3,
    };
    useLive.setState({
      score: { seq: 0, matchCycle: 1, innings: 1, recent: [] },
      balls: [],
    });
    match.mockImplementation(async (path) => {
      if (path === "/balls?since=0") return { balls: [ball1, ball2] };
      if (!path)
        return {
          seq: 2,
          score: "1/0",
          overs: "0.2",
          matchCycle: 1,
          innings: 1,
        };
      return [];
    });
    const sync = syncManualDelivery(ball2);
    expect(useLive.getState().score.seq).toBe(2);
    expect(useLive.getState().balls.map((b) => b.seq)).toEqual([2]);
    await sync;
    expect(useLive.getState().balls.map((b) => b.seq)).toEqual([1, 2]);
    expect(localStorage.getItem("krikbuzz-seq-demo")).toBe("2");
    await syncManualDelivery(ball2);
    expect(useLive.getState().balls.map((b) => b.seq)).toEqual([1, 2]);
    expect(
      match.mock.calls.filter(([path]) => path === "/balls?since=0"),
    ).toHaveLength(1);
  });
});
