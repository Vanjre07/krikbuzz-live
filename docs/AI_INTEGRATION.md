# AI integration

Configure AI_PROVIDER as gemini, groq or openrouter, then set AI_API_KEY and AI_MODEL. AI_BASE_URL can override the provider endpoint. AI_TIMEOUT_MS defaults to 4000. API keys stay server side.

The provider abstraction calls Gemini generateContent or an OpenAI-compatible chat completions endpoint using Java HttpClient. It treats questions and messages as untrusted input and constrains output to known intents or verified response choices.

Commentary uses deterministic verified ball text immediately. A claimable database job asks the provider to select one of the verified commentary variants; any other response is rejected. Accepted commentary is stored against the original sequence and broadcast independently. Failed commentary has one delayed retry. The worker prioritizes the latest delivery within 60 seconds, and older pending work expires into its existing factual fallback. Summary processing similarly selects a verified summary against three deterministic highlights.

Ask sends the user question for intent classification where configured and computes facts from database queries and current match state. The LLM cannot execute SQL or supply numeric values to the answer. Recognized questions have deterministic fallback answers. Unsupported or future questions receive a scoped refusal.

Moderation first checks obvious abuse and then requests a JSON ALLOW or REJECT classification. Invalid output is treated as provider unavailability. If the provider is unavailable, the deterministic fallback accepts only messages consisting of approved sports vocabulary, punctuation and digits; other messages return 503.

A valid provider key is required for live calls. See AI_NOTES.md for implementation tradeoffs.
## Shared quota control

AI_REQUESTS_PER_MINUTE (default 12) and AI_REQUESTS_PER_DAY (default 100) cap outbound requests across both backend instances through an atomic Redis budget. The latter is a rolling 24-hour application cap. Background commentary and summaries reserve part of the budget for interactive moderation and questions. HTTP 429 triggers a shared cooldown (using a numeric Retry-After value when provided, otherwise five minutes). When a permit is unavailable, the existing verified-data fallback remains available. Adjust these limits to the actual quota shown by Google AI Studio.

## Live provider verification

The configured Gemini 3.1 Flash-Lite model generated and persisted 142 verified commentary records and three verified innings summaries at the verification checkpoint. An initial direct API request returned HTTP 429, so the shared quota budget and cooldown were added and deployed. Subsequently a direct classification request returned HTTP 200 with the exact CURRENT_SCORE JSON intent, the public Ask endpoint returned the actual score, and the authenticated chat endpoint accepted a harmless message outside the local fallback vocabulary, confirming provider-backed moderation. Both backends and Nginx returned the configured VAPID public key. Actual background notification delivery still requires browser subscription and permission.