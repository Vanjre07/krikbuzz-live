import { describe, it, expect } from "vitest";
import { mergeBalls } from "./live";
describe("ball sequence reducer", () => {
  it("deduplicates and orders reconnect deliveries", () => {
    expect(
      mergeBalls(
        [{ seq: 2 }, { seq: 3 }],
        [{ seq: 1 }, { seq: 3 }, { seq: 4 }],
      ).map((x) => x.seq),
    ).toEqual([1, 2, 3, 4]);
  });
});
