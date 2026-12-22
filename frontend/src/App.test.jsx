import React from "react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import {
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
} from "@testing-library/react";
import App from "./App";
import { Scorecard, Prediction, Ask } from "./Panels";
const fixture = vi.hoisted(() => ({
  score: null,
  balls: [],
  rankings: [],
  chat: [],
  status: "live",
  scorecard: {
    innings: [{ number: 1, runs: 12, wickets: 1 }],
    batting: [
      {
        innings: 1,
        name: "Virat Kohli",
        runs: 9,
        balls: 5,
        fours: 1,
        sixes: 0,
        dismissed: false,
      },
    ],
    bowling: [
      {
        innings: 1,
        name: "Mitchell Starc",
        legal: 6,
        maidens: 0,
        runs: 12,
        wickets: 1,
      },
    ],
    extras: [{ innings: 1, extras: 3 }],
    fallOfWickets: [],
    overs: [],
  },
}));
const mockApi = vi.hoisted(() => ({
  post: vi.fn(),
  get: vi.fn(),
  delete: vi.fn(),
}));
vi.mock("./live", () => ({
  useLive: () => fixture,
  startLive: vi.fn(),
  stopLive: vi.fn(),
}));
vi.mock("./api", () => ({
  api: mockApi,
  match: vi.fn().mockResolvedValue([]),
  failure: (e) => e.message,
}));
afterEach(cleanup);
beforeEach(() => {
  localStorage.clear();
  vi.clearAllMocks();
});
describe("match centre components", () => {
  it("validates confirmation before submitting registration", () => {
    render(
      <MemoryRouter initialEntries={["/signup"]}>
        <App />
      </MemoryRouter>,
    );
    fireEvent.change(screen.getByLabelText("Name"), {
      target: { value: "Fan" },
    });
    fireEvent.change(screen.getByLabelText("Email"), {
      target: { value: "fan@example.com" },
    });
    const passwordInputs = document.querySelectorAll("input[type=password]");
    fireEvent.change(passwordInputs[0], { target: { value: "Example@123" } });
    fireEvent.change(passwordInputs[1], { target: { value: "different123" } });
    fireEvent.click(screen.getByRole("button", { name: "Create account" }));
    expect(screen.getByRole("alert").textContent).toBe("Passwords must match.");
    expect(mockApi.post).not.toHaveBeenCalled();
  });
  it("renders batting, bowling, and extras from the saved scorecard", () => {
    render(<Scorecard />);
    expect(screen.getByText("Virat Kohli")).toBeTruthy();
    expect(screen.getByText("Mitchell Starc")).toBeTruthy();
    expect(screen.getByText("Extras")).toBeTruthy();
    expect(screen.getByText("12/1")).toBeTruthy();
  });
  it("disables prediction choices after the window is closed", () => {
    render(
      <MemoryRouter>
        <Prediction
          score={{
            predictionAvailable: false,
            predictionOver: 0,
            innings: 1,
            matchCycle: 1,
          }}
        />
      </MemoryRouter>,
    );
    expect(screen.getByRole("button", { name: "6-10 RUNS" }).disabled).toBe(
      true,
    );
  });

  it("displays evidence-based analysis and sends previous questions with a follow-up", async () => {
    mockApi.post
      .mockResolvedValueOnce({
        answer: "Rohit Sharma has 36 runs.\n\nHe faced 6 balls.",
        source: "ai+match-data",
        model: "gemini-3.8-flash",
        matchCycle: 1,
      })
      .mockResolvedValueOnce({
        answer: "Rohit Sharma has a strike rate of 600.00.",
        source: "match-data",
        matchCycle: 1,
      });
    render(<Ask />);
    fireEvent.click(
      screen.getByRole("button", { name: "Who is the top scorer?" }),
    );
    await screen.findByText(/Rohit Sharma has 36 runs/);
    expect(screen.getByText(/gemini-3.8-flash/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Question"), {
      target: { value: "What about his strike rate?" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Send question" }));
    await screen.findByText("Rohit Sharma has a strike rate of 600.00.");
    expect(mockApi.post).toHaveBeenLastCalledWith(
      "/matches/demo/ask",
      {
        question: "What about his strike rate?",
        history: ["Who is the top scorer?"],
      },
      expect.objectContaining({ timeout: 30000 }),
    );
  });
});
