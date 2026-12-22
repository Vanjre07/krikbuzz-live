# AI implementation notes

The match simulator and provider calls have independent execution paths. The simulation transaction never waits for an LLM. Commentary initially uses verified deterministic text. The provider may choose from a small set of factual variants, rather than generating unrestricted details. This is deliberately conservative to prevent hallucination of shot direction, distance or player facts.

Ask the Match constructs a catalog of exact evidence from a single committed snapshot and persisted fixture details. A dedicated reasoning model selects evidence for analysis or follow-up questions, and Java renders the validated facts. It provides comparisons, milestone calculations, scoring trends and chase pressure; unavailable statistics and unrelated queries receive honest scoped responses.

The no-key moderation policy is restrictive. A provider-backed contextual policy needs real credentials and measurement. Never place API keys in a frontend environment variable.

Provider-backed behavior was subsequently verified against Gemini 3.1 Flash-Lite using the configured private credentials. The shared Redis budget limits calls, reserves capacity for interactive features and applies a cooldown on HTTP 429.

To sustain commentary coverage under the shared budget, the worker reuses a rendering choice from an actual verified provider response for each delivery outcome. Each line uses the current ball's player names and outcome and retains its source sequence. An asynchronous batch worker can subsequently upgrade AI-assisted lines to individualized model-verified lines when quota is available. The interface exposes the actual provenance. No model-generated numbers or free-form invented match facts enter the ball store.
