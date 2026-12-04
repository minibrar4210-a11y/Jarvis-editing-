package com.example.ui.navigation

object JarvisRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val AUTH = "auth"
    const val HOME = "home"
    const val NEW_PROJECT = "new_project"
    const val EDITOR = "editor/{projectId}"
    const val AI_STUDIO = "ai_studio"
    const val TEMPLATES = "templates"
    const val MUSIC_LIBRARY = "music_library"
    const val TEXT_STICKERS = "text_stickers"
    const val EXPORT_STUDIO = "export_studio/{projectId}"
    const val MY_PROJECTS = "my_projects"
    const val SETTINGS = "settings"
    const val PREMIUM = "premium"

    fun editorRoute(projectId: String): String = "editor/$projectId"
    fun exportRoute(projectId: String): String = "export_studio/$projectId"
}
