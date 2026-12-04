package com.example.data.local

import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackItem
import com.example.model.ClipKeyframe
import com.example.model.ColorAdjustments
import com.example.model.CropMode
import com.example.model.ExportResolution
import com.example.model.FilterPreset
import com.example.model.MediaClip
import com.example.model.MediaType
import com.example.model.StickerOverlayItem
import com.example.model.TextAnimationStyle
import com.example.model.TextOverlayItem
import com.example.model.TransitionType
import com.example.model.VideoProject
import org.json.JSONArray
import org.json.JSONObject

object ProjectJsonCodec {

    fun encode(project: VideoProject): String {
        val root = JSONObject().apply {
            put("id", project.id)
            put("name", project.name)
            put("aspectRatio", project.aspectRatio.id)
            put("targetFps", project.targetFps)
            put("targetResolution", project.targetResolution.id)
            put("filterPreset", project.filterPreset.id)
            put("brightness", project.colorAdjustments.brightness.toDouble())
            put("contrast", project.colorAdjustments.contrast.toDouble())
            put("saturation", project.colorAdjustments.saturation.toDouble())
            put("lastExportPath", project.lastExportPath ?: JSONObject.NULL)
            put("isDraftAutoSaved", project.isDraftAutoSaved)
            put("createdAtMs", project.createdAtMs)
            put("updatedAtMs", project.updatedAtMs)

            put("clips", JSONArray().apply {
                project.clips.forEach { clip ->
                    put(JSONObject().apply {
                        put("id", clip.id)
                        put("uriString", clip.uriString)
                        put("displayName", clip.displayName)
                        put("mediaType", clip.mediaType.name)
                        put("originalDurationMs", clip.originalDurationMs)
                        put("trimStartMs", clip.trimStartMs)
                        put("trimEndMs", clip.trimEndMs)
                        put("width", clip.width)
                        put("height", clip.height)
                        put("thumbnailPath", clip.thumbnailPath ?: JSONObject.NULL)
                        put("speed", clip.speed.toDouble())
                        put("rotationDegrees", clip.rotationDegrees)
                        put("flipHorizontal", clip.flipHorizontal)
                        put("cropMode", clip.cropMode.id)
                        put("isReversed", clip.isReversed)
                        put("reversedUriString", clip.reversedUriString ?: JSONObject.NULL)
                        put("volume", clip.volume.toDouble())
                        put("audioFadeInMs", clip.audioFadeInMs)
                        put("audioFadeOutMs", clip.audioFadeOutMs)
                        put("transitionAfter", clip.transitionAfter.id)
                        put("keyframes", JSONArray().apply {
                            clip.keyframes.forEach { kf ->
                                put(JSONObject().apply {
                                    put("id", kf.id)
                                    put("timeOffsetMs", kf.timeOffsetMs)
                                    put("scale", kf.scale.toDouble())
                                    put("translationX", kf.translationX.toDouble())
                                    put("translationY", kf.translationY.toDouble())
                                    put("rotationDegrees", kf.rotationDegrees.toDouble())
                                    put("opacity", kf.opacity.toDouble())
                                })
                            }
                        })
                    })
                }
            })

            put("audioTracks", JSONArray().apply {
                project.audioTracks.forEach { track ->
                    put(JSONObject().apply {
                        put("id", track.id)
                        put("uriString", track.uriString)
                        put("title", track.title)
                        put("durationMs", track.durationMs)
                        put("startOnTimelineMs", track.startOnTimelineMs)
                        put("volume", track.volume.toDouble())
                        put("muted", track.muted)
                        put("isSynthesized", track.isSynthesized)
                        put("fadeInMs", track.fadeInMs)
                        put("fadeOutMs", track.fadeOutMs)
                    })
                }
            })

            put("textOverlays", JSONArray().apply {
                project.textOverlays.forEach { overlay ->
                    put(JSONObject().apply {
                        put("id", overlay.id)
                        put("text", overlay.text)
                        put("fontId", overlay.fontId)
                        put("colorHex", overlay.colorHex)
                        put("backgroundHex", overlay.backgroundHex)
                        put("fontSizeSp", overlay.fontSizeSp.toDouble())
                        put("startMs", overlay.startMs)
                        put("endMs", overlay.endMs)
                        put("normalizedX", overlay.normalizedX.toDouble())
                        put("normalizedY", overlay.normalizedY.toDouble())
                        put("isSubtitle", overlay.isSubtitle)
                        put("hasGlow", overlay.hasGlow)
                        put("animation", overlay.animation.id)
                    })
                }
            })

            put("stickers", JSONArray().apply {
                project.stickers.forEach { sticker ->
                    put(JSONObject().apply {
                        put("id", sticker.id)
                        put("symbol", sticker.symbol)
                        put("label", sticker.label)
                        put("accentHex", sticker.accentHex)
                        put("startMs", sticker.startMs)
                        put("endMs", sticker.endMs)
                        put("normalizedX", sticker.normalizedX.toDouble())
                        put("normalizedY", sticker.normalizedY.toDouble())
                        put("scale", sticker.scale.toDouble())
                    })
                }
            })

            put("beatMarkersMs", JSONArray().apply {
                project.beatMarkersMs.forEach { put(it) }
            })
        }
        return root.toString()
    }

    fun decode(rawJson: String): VideoProject {
        val root = JSONObject(rawJson)
        val clipsJson = root.optJSONArray("clips") ?: JSONArray()
        val clips = (0 until clipsJson.length()).map { i ->
            val obj = clipsJson.getJSONObject(i)
            MediaClip(
                id = obj.optString("id"),
                uriString = obj.optString("uriString"),
                displayName = obj.optString("displayName", "Clip ${i + 1}"),
                mediaType = runCatching { MediaType.valueOf(obj.optString("mediaType", "VIDEO")) }
                    .getOrDefault(MediaType.VIDEO),
                originalDurationMs = obj.optLong("originalDurationMs", 5000L),
                trimStartMs = obj.optLong("trimStartMs", 0L),
                trimEndMs = obj.optLong("trimEndMs", 5000L),
                width = obj.optInt("width", 0),
                height = obj.optInt("height", 0),
                thumbnailPath = if (obj.isNull("thumbnailPath")) null else obj.optString("thumbnailPath").ifBlank { null },
                speed = obj.optDouble("speed", 1.0).toFloat(),
                rotationDegrees = obj.optInt("rotationDegrees", 0),
                flipHorizontal = obj.optBoolean("flipHorizontal", false),
                cropMode = CropMode.fromId(obj.optString("cropMode", "fit")),
                isReversed = obj.optBoolean("isReversed", false),
                reversedUriString = if (obj.isNull("reversedUriString")) null else obj.optString("reversedUriString").ifBlank { null },
                volume = obj.optDouble("volume", 1.0).toFloat(),
                audioFadeInMs = obj.optLong("audioFadeInMs", 0L),
                audioFadeOutMs = obj.optLong("audioFadeOutMs", 0L),
                keyframes = (obj.optJSONArray("keyframes") ?: JSONArray()).let { arr ->
                    (0 until arr.length()).map { kIdx ->
                        val kObj = arr.getJSONObject(kIdx)
                        ClipKeyframe(
                            id = kObj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            timeOffsetMs = kObj.optLong("timeOffsetMs", 0L),
                            scale = kObj.optDouble("scale", 1.0).toFloat(),
                            translationX = kObj.optDouble("translationX", 0.0).toFloat(),
                            translationY = kObj.optDouble("translationY", 0.0).toFloat(),
                            rotationDegrees = kObj.optDouble("rotationDegrees", 0.0).toFloat(),
                            opacity = kObj.optDouble("opacity", 1.0).toFloat()
                        )
                    }
                },
                transitionAfter = TransitionType.fromId(obj.optString("transitionAfter", "none"))
            )
        }

        val audioJson = root.optJSONArray("audioTracks") ?: JSONArray()
        val audioTracks = (0 until audioJson.length()).map { i ->
            val obj = audioJson.getJSONObject(i)
            AudioTrackItem(
                id = obj.optString("id"),
                uriString = obj.optString("uriString"),
                title = obj.optString("title", "Audio Track"),
                durationMs = obj.optLong("durationMs", 15000L),
                startOnTimelineMs = obj.optLong("startOnTimelineMs", 0L),
                volume = obj.optDouble("volume", 0.8).toFloat(),
                muted = obj.optBoolean("muted", false),
                isSynthesized = obj.optBoolean("isSynthesized", false),
                fadeInMs = obj.optLong("fadeInMs", 0L),
                fadeOutMs = obj.optLong("fadeOutMs", 0L)
            )
        }

        val textsJson = root.optJSONArray("textOverlays") ?: JSONArray()
        val textOverlays = (0 until textsJson.length()).map { i ->
            val obj = textsJson.getJSONObject(i)
            TextOverlayItem(
                id = obj.optString("id"),
                text = obj.optString("text"),
                fontId = obj.optString("fontId", "orbitron"),
                colorHex = obj.optLong("colorHex", 0xFF00E5FF),
                backgroundHex = obj.optLong("backgroundHex", 0x9906070B),
                fontSizeSp = obj.optDouble("fontSizeSp", 24.0).toFloat(),
                startMs = obj.optLong("startMs", 0L),
                endMs = obj.optLong("endMs", 4000L),
                normalizedX = obj.optDouble("normalizedX", 0.5).toFloat(),
                normalizedY = obj.optDouble("normalizedY", 0.78).toFloat(),
                isSubtitle = obj.optBoolean("isSubtitle", false),
                hasGlow = obj.optBoolean("hasGlow", true),
                animation = TextAnimationStyle.fromId(obj.optString("animation", "none"))
            )
        }

        val stickersJson = root.optJSONArray("stickers") ?: JSONArray()
        val stickers = (0 until stickersJson.length()).map { i ->
            val obj = stickersJson.getJSONObject(i)
            StickerOverlayItem(
                id = obj.optString("id"),
                symbol = obj.optString("symbol", "REC"),
                label = obj.optString("label", "REC"),
                accentHex = obj.optLong("accentHex", 0xFF9B5DE5),
                startMs = obj.optLong("startMs", 0L),
                endMs = obj.optLong("endMs", 4000L),
                normalizedX = obj.optDouble("normalizedX", 0.82).toFloat(),
                normalizedY = obj.optDouble("normalizedY", 0.18).toFloat(),
                scale = obj.optDouble("scale", 1.0).toFloat()
            )
        }

        val beatsJson = root.optJSONArray("beatMarkersMs") ?: JSONArray()
        val beatMarkers = (0 until beatsJson.length()).map { i -> beatsJson.optLong(i) }

        val exportPath = if (root.isNull("lastExportPath")) null else root.optString("lastExportPath")

        return VideoProject(
            id = root.optString("id"),
            name = root.optString("name", "Untitled Cyber Edit"),
            aspectRatio = AspectRatioPreset.fromId(root.optString("aspectRatio", "9:16")),
            targetFps = root.optInt("targetFps", 30),
            targetResolution = ExportResolution.fromId(root.optString("targetResolution", "1080p")),
            filterPreset = FilterPreset.fromId(root.optString("filterPreset", "original")),
            colorAdjustments = ColorAdjustments(
                brightness = root.optDouble("brightness", 0.0).toFloat(),
                contrast = root.optDouble("contrast", 1.0).toFloat(),
                saturation = root.optDouble("saturation", 1.0).toFloat()
            ),
            clips = clips,
            audioTracks = audioTracks,
            textOverlays = textOverlays,
            stickers = stickers,
            beatMarkersMs = beatMarkers,
            lastExportPath = exportPath,
            isDraftAutoSaved = root.optBoolean("isDraftAutoSaved", false),
            createdAtMs = root.optLong("createdAtMs", System.currentTimeMillis()),
            updatedAtMs = root.optLong("updatedAtMs", System.currentTimeMillis())
        )
    }
}
