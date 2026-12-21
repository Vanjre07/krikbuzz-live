# AI integration

Configure AI_PROVIDER as gemini, groq or openrouter, then set AI_API_KEY and AI_MODEL. AI_BASE_URL can override the provider endpoint. AI_TIMEOUT_MS defaults to 4000. API keys stay server side.

The provider abstraction calls Gemini generateContent or an OpenAI-compatible chat completions endpoint using Java HttpClient. It treats questions and messages as untrusted input and constrains output to known intents or verified response choices.

Commentary uses deterministic verified ball text immediately. A claimable database job asks the provider to select one of the verified commentary variants; any other response is rejected. Accepted commentary is stored against the original sequence and broadcast independently. Failed commentary has one delayed retry. Summary processing similarly selects a verified summary against three deterministic highlights.

Ask sends the user question for intent classification where configured and computes facts from database queries and current match state. The LLM cannot execute SQL or supply numeric values to the answer. Recognized questions have deterministic fallback answers. Unsupported or future questions receive a scoped refusal.

Moderation first checks obvious abuse and then requests a JSON ALLOW or REJECT classification. Invalid output is treated as provider unavailability. If the provider is unavailable, the deterministic fallback accepts only messages consisting of approved sports vocabulary, punctuation and digits; other messages return 503.

External model behavior and credentials require live verification with a valid API key. See AI_NOTES.md for implementation tradeoffs.