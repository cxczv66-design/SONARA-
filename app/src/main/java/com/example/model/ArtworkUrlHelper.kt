package com.example.model

object ArtworkUrlHelper {

    fun normalizeArtworkUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val httpsUrl = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> return null
        }

        return when {
            httpsUrl.contains("googleusercontent.com", ignoreCase = true) ||
                httpsUrl.contains("ggpht.com", ignoreCase = true) -> {
                val base = httpsUrl.substringBefore("=")
                "$base=w544-h544-l90-rj"
            }

            isYoutubeThumbHost(httpsUrl) -> {
                val videoId = extractYoutubeThumbVideoId(httpsUrl)
                if (videoId != null) {
                    "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                } else {
                    httpsUrl
                }
            }

            else -> httpsUrl
        }
    }

    fun candidateUrls(rawUrl: String?): List<String> {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotBlank() } ?: return emptyList()
        val httpsOriginal = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> return emptyList()
        }

        val candidates = linkedSetOf<String>()
        when {
            httpsOriginal.contains("googleusercontent.com", ignoreCase = true) ||
                httpsOriginal.contains("ggpht.com", ignoreCase = true) -> {
                val base = httpsOriginal.substringBefore("=")
                candidates.add("$base=w544-h544-l90-rj")
                candidates.add("$base=w320-h320-l90-rj")
                candidates.add(httpsOriginal)
            }

            isYoutubeThumbHost(httpsOriginal) -> {
                val videoId = extractYoutubeThumbVideoId(httpsOriginal)
                if (videoId != null) {
                    candidates.add("https://i.ytimg.com/vi/$videoId/sddefault.jpg")
                    candidates.add("https://i.ytimg.com/vi/$videoId/hqdefault.jpg")
                    candidates.add("https://i.ytimg.com/vi/$videoId/mqdefault.jpg")
                }
                candidates.add(httpsOriginal)
            }

            else -> {
                candidates.add(httpsOriginal)
            }
        }
        return candidates.toList()
    }

    private fun isYoutubeThumbHost(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("i.ytimg.com") ||
            lower.contains("i9.ytimg.com") ||
            lower.contains("img.youtube.com")
    }

    private fun extractYoutubeThumbVideoId(url: String): String? {
        val match = Regex("/vi(?:_webp)?/([^/?]+)").find(url)
        return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }
}
