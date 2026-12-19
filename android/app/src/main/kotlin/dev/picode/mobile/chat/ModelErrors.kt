package dev.picode.mobile.chat

/**
 * Provider failures that have a clear recovery on the phone. Returns the short message to show
 * instead of the raw provider payload, or null to keep the provider's own words.
 */
fun modelErrorMessage(raw: String): String? {
  val lower = raw.lowercase()
  return when {
    "model_not_found" in lower || "model not found" in lower ->
      "That model is not available on this provider. Pick another model."
    "invalid api key" in lower || "auth_error" in lower ->
      "The provider rejected the API key. Check the providers in PiCode on your PC."
    else -> null
  }
}
