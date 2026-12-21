# AI implementation notes

The match simulator and provider calls have independent execution paths. The simulation transaction never waits for an LLM. Commentary initially uses verified deterministic text. The provider may choose from a small set of factual variants, rather than generating unrestricted details. This is deliberately conservative to prevent hallucination of shot direction, distance or player facts.

Ask the Match classifies questions but constructs numeric answers from persisted data. Some historical and nuanced questions remain unsupported, especially ambiguous player names or questions requiring statistics across matches. A deterministic refusal is provided for explicit future, career and unrelated prompts.

The no-key moderation policy is restrictive. A provider-backed contextual policy needs real credentials and measurement. Never place API keys in a frontend environment variable.

Provider-backed behavior was subsequently verified against Gemini 3.1 Flash-Lite using the configured private credentials. The shared Redis budget limits calls, reserves capacity for interactive features and applies a cooldown on HTTP 429.