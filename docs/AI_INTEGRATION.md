# AI integration

Configure AI_PROVIDER as gemini, groq or openrouter, then set AI_API_KEY and AI_MODEL. AI_BASE_URL can override the provider endpoint. AI_TIMEOUT_MS defaults to 4000. API keys stay server side.

The provider abstraction calls Gemini generateContent or an OpenAI-compatible chat completions endpoint using Java HttpClient. It treats questions and messages as untrusted input and constrains output to known intents or verified response choices.

Commentary uses deterministic verified ball text immediately. A claimable database job asks the provider to select one of the verified commentary variants; any other response is rejected. Accepted commentary is stored against the original sequence and broadcast independently. Failed commentary has one delayed retry. The worker prioritizes the latest delivery within 60 seconds, and older pending work expires into its existing factual fallback. Summary processing similarly selects a verified summary against three deterministic highlights.

Ask the Match captures the committed cycle and sequence, reads its deliveries and persisted fixture metadata, and computes an evidence catalog in Java. It answers direct factual questions immediately. Analytical or ambiguous questions can use a separate reasoning model to select up to four verified evidence IDs in relevance order. Numerical values and explanations are rendered from those validated facts. Follow-up requests may include up to four earlier user questions. The answer identifies the actual model, source and snapshot sequence. Unsupported information receives a scoped response.

Moderation first checks obvious abuse and then requests a JSON ALLOW or REJECT classification. Invalid output is treated as provider unavailability. If the provider is unavailable, the deterministic fallback accepts only messages consisting of approved sports vocabulary, punctuation and digits; other messages return 503.

A valid provider key is required for live calls. See AI_NOTES.md for implementation tradeoffs.
## Shared quota control

AI_REQUESTS_PER_MINUTE (default 12) and AI_REQUESTS_PER_DAY (default 100) cap outbound requests across both backend instances through an atomic Redis budget. The latter is a rolling 24-hour application cap. Background commentary and summaries reserve part of the budget for interactive moderation and questions. HTTP 429 triggers a shared cooldown (using a numeric Retry-After value when provided, otherwise five minutes). When a permit is unavailable, the existing verified-data fallback remains available. Adjust these limits to the actual quota shown by Google AI Studio.

## Live provider verification

The configured Gemini 3.1 Flash-Lite model generated and persisted 142 verified commentary records and three verified innings summaries at the verification checkpoint. An initial direct API request returned HTTP 429, so the shared quota budget and cooldown were added and deployed. Subsequently a direct classification request returned HTTP 200 with the exact CURRENT_SCORE JSON intent, the public Ask endpoint returned the actual score, and the authenticated chat endpoint accepted a harmless message outside the local fallback vocabulary, confirming provider-backed moderation. Both backends and Nginx returned the configured VAPID public key. Actual background notification delivery still requires browser subscription and permission.
## Match assistant reasoning and fixture metadata

Set AI_ASK_MODEL=gemini-3.8-flash, AI_ASK_THINKING_LEVEL=medium and AI_ASK_TIMEOUT_MS=25000 to use a dedicated Flash reasoning model for analysis. The commentary and moderation models still use AI_MODEL. If the reasoning model is temporarily unavailable, the configured general model may be tried within the same total timeout and shared quota; factual analysis is available even without a provider. The assistant does not expose internal thought traces.

The fixture records the simulated toss outcome, venue, series, format, start time, captains, vice-captains, coaches, wicketkeepers and full playing XIs. The toss winner alternates by persisted cycle and its bat/bowl decision follows the actual batting order. The named coaches and captains are assignments for the demo roster. Pitch, weather, officials and Player of the Match awards are not separately simulated.

Example questions: "Who won the toss?", "Who is India's captain and coach?", "Show Australia's playing XI", "Compare Rohit Sharma and Virat Kohli", "Who has the advantage and why?", "What changed in the last two overs?", "What about his strike rate?", "Give me all match details."