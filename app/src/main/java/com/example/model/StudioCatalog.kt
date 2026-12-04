package com.example.model

object StudioCatalog {

    val exportPresets: List<ExportPreset> = listOf(
        ExportPreset(
            id = "reels_1080_60",
            name = "Reels / Shorts Pro",
            description = "Vertical 9:16 crisp 1080p at 60fps for social feeds",
            resolution = ExportResolution.FHD_1080P,
            fps = 60,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16
        ),
        ExportPreset(
            id = "youtube_4k",
            name = "YouTube 4K Cinema",
            description = "Widescreen 16:9 UHD 4K master with HEVC efficiency",
            resolution = ExportResolution.UHD_4K,
            fps = 30,
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            useHevc = true
        ),
        ExportPreset(
            id = "youtube_1080",
            name = "YouTube 1080p Standard",
            description = "Balanced 16:9 Full HD H.264 with universal playback",
            resolution = ExportResolution.FHD_1080P,
            fps = 30,
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9
        ),
        ExportPreset(
            id = "fast_draft_720",
            name = "Fast Offline Draft",
            description = "Quick 720p render optimized for low-memory devices",
            resolution = ExportResolution.HD_720P,
            fps = 24,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16
        ),
        ExportPreset(
            id = "square_promo",
            name = "Square Feed Promo",
            description = "Clean 1:1 1080p render for product launches & ads",
            resolution = ExportResolution.FHD_1080P,
            fps = 30,
            aspectRatio = AspectRatioPreset.SQUARE_1_1
        )
    )

    val templates: List<TemplatePreset> = listOf(
        TemplatePreset(
            id = "cyber_reel",
            title = "Cyberpunk Velocity Reel",
            category = "Reels",
            durationLabel = "15s • 128 BPM",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            filterPreset = FilterPreset.CYBER_NEON,
            transition = TransitionType.NEON_FLASH,
            starterTitle = "CYBER VELOCITY",
            starterFontId = "orbitron",
            beatBpm = 128,
            accentHex = 0xFF00E5FF
        ),
        TemplatePreset(
            id = "synth_intro",
            title = "Synthwave Tech Intro",
            category = "YouTube",
            durationLabel = "10s • 120 BPM",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            filterPreset = FilterPreset.SYNTHWAVE,
            transition = TransitionType.ZOOM_PUNCH,
            starterTitle = "SYSTEM ONLINE",
            starterFontId = "orbitron",
            beatBpm = 120,
            accentHex = 0xFF9B5DE5
        ),
        TemplatePreset(
            id = "noir_trailer",
            title = "Obsidian Cinema Trailer",
            category = "Cinema",
            durationLabel = "20s • 96 BPM",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            filterPreset = FilterPreset.OBSIDIAN_NOIR,
            transition = TransitionType.CROSS_DISSOLVE,
            starterTitle = "CHAPTER ONE",
            starterFontId = "playfair",
            beatBpm = 96,
            accentHex = 0xFFFF2E93
        ),
        TemplatePreset(
            id = "glitch_beat",
            title = "Hyper Glitch Beat Sync",
            category = "Trending",
            durationLabel = "12s • 140 BPM",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            filterPreset = FilterPreset.HIGH_CONTRAST,
            transition = TransitionType.GLITCH_CUT,
            starterTitle = "BEAT DROP",
            starterFontId = "bebas_neue",
            beatBpm = 140,
            accentHex = 0xFF00F5A0
        ),
        TemplatePreset(
            id = "teal_vlog",
            title = "Electric Teal Vlog",
            category = "Vlog",
            durationLabel = "30s • 105 BPM",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            filterPreset = FilterPreset.ELECTRIC_TEAL,
            transition = TransitionType.SLIDE_LEFT,
            starterTitle = "NIGHT DRIVE",
            starterFontId = "space_grotesk",
            beatBpm = 105,
            accentHex = 0xFF00E5FF
        ),
        TemplatePreset(
            id = "square_drop",
            title = "Neon Product Drop",
            category = "Promo",
            durationLabel = "15s • 124 BPM",
            aspectRatio = AspectRatioPreset.SQUARE_1_1,
            filterPreset = FilterPreset.VAPOR_MINT,
            transition = TransitionType.ZOOM_PUNCH,
            starterTitle = "LIMITED DROP",
            starterFontId = "bebas_neue",
            beatBpm = 124,
            accentHex = 0xFFFFB703
        )
    )

    data class StickerPreset(val symbol: String, val label: String, val accentHex: Long)

    val stickers: List<StickerPreset> = listOf(
        StickerPreset("● REC", "REC HUD", 0xFFFF2E93),
        StickerPreset("4K UHD", "4K Badge", 0xFF00E5FF),
        StickerPreset("AI FX", "AI Spark", 0xFF9B5DE5),
        StickerPreset("⚡ BOOST", "Energy", 0xFFFFB703),
        StickerPreset("▶ LIVE", "Live Tag", 0xFF00F5A0),
        StickerPreset("★ PRO", "Creator Pro", 0xFF00E5FF),
        StickerPreset("♫ SYNC", "Beat Sync", 0xFF9B5DE5),
        StickerPreset("NEW DROP", "Launch", 0xFFFF2E93)
    )

    data class TextStylePreset(
        val name: String,
        val sampleText: String,
        val fontId: String,
        val colorHex: Long,
        val backgroundHex: Long,
        val hasGlow: Boolean,
        val isSubtitle: Boolean
    )

    val textStylePresets: List<TextStylePreset> = listOf(
        TextStylePreset("Cyber Title", "JARVIS MODE", "orbitron", 0xFF00E5FF, 0xAA06070B, true, false),
        TextStylePreset("Kinetic Impact", "WATCH THIS", "bebas_neue", 0xFFFF2E93, 0xBB0B0D16, true, false),
        TextStylePreset("Cinema Serif", "ACT I — NIGHTFALL", "playfair", 0xFFF4F7FF, 0x8806070B, false, false),
        TextStylePreset("HUD Timecode", "CAM 01 • 60FPS", "jetbrains_mono", 0xFF00F5A0, 0xCC06070B, true, false),
        TextStylePreset("Neon Subtitle", "Dynamic auto captions", "space_grotesk", 0xFFFFFFFF, 0xDD1A1F35, true, true),
        TextStylePreset("Minimal Clean", "Shot on Mobile", "inter", 0xFFE2E8F0, 0x9906070B, false, true)
    )
}
