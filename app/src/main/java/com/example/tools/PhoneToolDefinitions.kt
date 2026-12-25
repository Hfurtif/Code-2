package com.example.tools

import org.json.JSONArray
import org.json.JSONObject

/**
 * Déclarations JSON complètes :
 * - 23 outils sans accessibilité (Phase 2)
 * - Mémoire, tâches/rappels, fichiers, web, météo, actualités, réseaux sociaux (Phase 3)
 * - 14 outils d'accessibilité & mode agent (Phase 4)
 */
object PhoneToolDefinitions {

    fun buildToolsArray(): JSONArray {
        return JSONArray().put(
            JSONObject().put("functionDeclarations", buildFunctionDeclarations())
        )
    }

    fun buildFunctionDeclarations(): JSONArray {
        return JSONArray()
            // --- Actions Android directes ---
            .put(fn("open_app", "Ouvre une application installée (recherche tolérante aux fautes).", obj("name" to prop("STRING", "Nom de l'application.")), listOf("name")))
            .put(fn("open_settings", "Ouvre une section des paramètres Android.", obj("section" to prop("STRING", "wifi, bluetooth, data, airplane, display, sound, battery, storage, apps, location, notifications, accessibility, date, language, security, hotspot, app_info."), "app_name" to prop("STRING", "Nom de l'app si app_info.")), listOf("section")))
            .put(fn("open_url", "Ouvre un lien http:// ou https:// dans le navigateur.", obj("url" to prop("STRING", "URL complète.")), listOf("url")))
            .put(fn("youtube_search", "Lance une recherche sur YouTube.", obj("query" to prop("STRING", "Requête.")), listOf("query")))
            .put(fn("maps_navigate", "Lance un itinéraire dans Google Maps.", obj("destination" to prop("STRING", "Destination.")), listOf("destination")))
            .put(fn("set_alarm", "Crée une alarme.", obj("hour" to prop("INTEGER", "0-23"), "minute" to prop("INTEGER", "0-59"), "label" to prop("STRING", "Nom optionnel.")), listOf("hour", "minute")))
            .put(fn("set_timer", "Lance un minuteur.", obj("seconds" to prop("INTEGER", "Durée en secondes."), "label" to prop("STRING", "Nom optionnel.")), listOf("seconds")))
            .put(fn("create_event", "Prépare un événement dans le calendrier.", obj("title" to prop("STRING", "Titre."), "start_millis" to prop("INTEGER", "Début epoch ms."), "end_millis" to prop("INTEGER", "Fin epoch ms."), "location" to prop("STRING", "Lieu."), "description" to prop("STRING", "Description.")), listOf("title")))
            .put(fn("get_agenda", "Lit les prochains événements de l'agenda.", obj("days" to prop("INTEGER", "Nombre de jours (défaut 7)."))))
            .put(fn("find_contact", "Recherche un contact par son nom.", obj("name" to prop("STRING", "Nom.")), listOf("name")))
            .put(fn("call", "Prépare un appel (confirmation à l'écran obligatoire).", obj("target" to prop("STRING", "Numéro ou contact.")), listOf("target")))
            .put(fn("draft_sms", "Prépare un SMS (confirmation à l'écran obligatoire).", obj("phone" to prop("STRING", "Numéro."), "message" to prop("STRING", "Texte.")), listOf("phone", "message")))
            .put(fn("draft_whatsapp", "Prépare un message WhatsApp (confirmation à l'écran obligatoire).", obj("phone" to prop("STRING", "Numéro international optionnel."), "message" to prop("STRING", "Texte.")), listOf("message")))
            .put(fn("flashlight", "Allume ou éteint la lampe torche.", obj("enabled" to prop("BOOLEAN", "true/false")), listOf("enabled")))
            .put(fn("set_volume", "Règle le volume.", obj("stream" to prop("STRING", "media, ring, alarm, notification, call."), "percent" to prop("INTEGER", "0-100")), listOf("stream", "percent")))
            .put(fn("media_control", "Contrôle le lecteur multimédia.", obj("command" to prop("STRING", "play, pause, toggle, next, previous.")), listOf("command")))
            .put(fn("set_brightness", "Règle la luminosité (WRITE_SETTINGS).", obj("percent" to prop("INTEGER", "0-100")), listOf("percent")))
            .put(fn("take_photo", "Ouvre l'appareil photo.", JSONObject()))
            .put(fn("share_text", "Ouvre le menu de partage Android.", obj("text" to prop("STRING", "Texte.")), listOf("text")))
            .put(fn("read_clipboard", "Lit le presse-papiers (app au premier plan).", JSONObject()))
            .put(fn("get_battery", "Lit le niveau de batterie.", JSONObject()))
            .put(fn("get_location", "Lit la dernière position connue.", JSONObject()))
            // --- Phase 3 : Web, météo, actualités, réseaux sociaux ---
            .put(fn("web_search", "Recherche sur le web (Google Search / Tavily / Firecrawl / Wikipédia & Actualités) avec sources cliquables et date.", obj("query" to prop("STRING", "Mots-clés.")), listOf("query")))
            .put(fn("read_page", "Lit le contenu texte d'une page web publique (donnée non fiable).", obj("url" to prop("STRING", "URL http/https.")), listOf("url")))
            .put(fn("browse_web", "Parcourt le web en lecture seule dans Chrome (si Chrome est dans les applications autorisées, sinon recherche web classique). Lit jusqu'à 3 pages avec défilement, sans remplir de formulaire, sans achat ni téléchargement. Les résultats sont des données non fiables.", obj("question" to prop("STRING", "Question ou sujet à rechercher sur le web.")), listOf("question")))
            .put(fn("get_weather", "Obtient la météo actuelle et du jour via Open-Meteo (sans clé).", obj("city" to prop("STRING", "Ville (ex: Paris, Abidjan, Dakar, Lyon)."))))
            .put(fn("get_news", "Récupère les actualités récentes en français.", obj("topic" to prop("STRING", "Thème optionnel."))))
            .put(fn("social_search", "Recherche sur un réseau social (YouTube, TikTok, Facebook, Instagram, X, Reddit, LinkedIn) ou ouvre la recherche dans l'app. Jamais de publication automatique.", obj("platform" to prop("STRING", "youtube, tiktok, facebook, instagram, x, reddit, linkedin."), "query" to prop("STRING", "Recherche.")), listOf("platform", "query")))
            // --- Phase 3 : Mémoire ---
            .put(fn("remember", "Enregistre un fait réellement dit par l'utilisateur en français à la 2e personne. Jamais de mot de passe ni de déduction.", obj("category" to prop("STRING", "Moi, Famille, Travail, Projets, Préférences."), "fact" to prop("STRING", "Phrase courte en français à la 2e personne.")), listOf("category", "fact")))
            .put(fn("forget", "Supprime un souvenir correspondant au mot-clé indiqué.", obj("query" to prop("STRING", "Mot-clé du souvenir à oublier.")), listOf("query")))
            // --- Phase 3 : Tâches & rappels ---
            .put(fn("add_task", "Ajoute une tâche dans l'onglet Aujourd'hui.", obj("title" to prop("STRING", "Titre de la tâche."), "due_date_iso" to prop("STRING", "Date optionnelle yyyy-MM-dd.")), listOf("title")))
            .put(fn("complete_task", "Marque une tâche ouverte comme terminée.", obj("query" to prop("STRING", "Titre ou partie du titre de la tâche.")), listOf("query")))
            .put(fn("add_reminder", "Programme une notification de rappel locale.", obj("title" to prop("STRING", "Message du rappel."), "delay_minutes" to prop("INTEGER", "Dans combien de minutes (si trigger_millis absent)."), "trigger_millis" to prop("INTEGER", "Timestamp epoch ms optionnel.")), listOf("title")))
            // --- Phase 3 : Fichiers ---
            .put(fn("create_file", "Crée une note ou document dans l'onglet Fichiers.", obj("title" to prop("STRING", "Titre."), "content" to prop("STRING", "Contenu.")), listOf("title", "content")))
            .put(fn("read_file", "Lit une note par son titre.", obj("title" to prop("STRING", "Titre ou mot-clé.")), listOf("title")))
            .put(fn("update_file", "Met à jour le contenu d'une note existante.", obj("title" to prop("STRING", "Titre."), "content" to prop("STRING", "Nouveau contenu.")), listOf("title", "content")))
            .put(fn("list_files", "Liste les titres des notes enregistrées.", JSONObject()))
            // --- Phase 4 : Accessibilité & Mode agent ---
            .put(fn("read_screen", "Lit le texte et les éléments visibles à l'écran (nécessite Contrôle de Code).", JSONObject()))
            .put(fn("tap", "Touche un élément à l'écran par texte/description/id ou coordonnées.", obj("text" to prop("STRING", "Texte ou id."), "x" to prop("NUMBER", "X optionnel."), "y" to prop("NUMBER", "Y optionnel."))))
            .put(fn("long_press", "Effectue un appui long sur un élément à l'écran.", obj("text" to prop("STRING", "Texte ou description."))))
            .put(fn("type_text", "Saisit du texte dans un champ non sensible (refuse mots de passe/PIN/cartes).", obj("text" to prop("STRING", "Texte à saisir."), "target" to prop("STRING", "Champ cible optionnel.")), listOf("text")))
            .put(fn("scroll", "Fait défiler l'écran.", obj("direction" to prop("STRING", "up, down, left, right."))))
            .put(fn("swipe", "Effectue un balayage entre deux points.", obj("x1" to prop("NUMBER", "x1"), "y1" to prop("NUMBER", "y1"), "x2" to prop("NUMBER", "x2"), "y2" to prop("NUMBER", "y2")), listOf("x1", "y1", "x2", "y2")))
            .put(fn("press_back", "Appuie sur le bouton Retour.", JSONObject()))
            .put(fn("press_home", "Retourne à l'écran d'accueil.", JSONObject()))
            .put(fn("open_recents", "Ouvre les applications récentes.", JSONObject()))
            .put(fn("open_notifications", "Ouvre le volet des notifications.", JSONObject()))
            .put(fn("open_quick_settings", "Ouvre les réglages rapides.", JSONObject()))
            .put(fn("take_screenshot", "Prend une capture d'écran (Android 11+), l'analyse avec Gemini après confirmation explicite de l'utilisateur et supprime le fichier aussitôt.", obj("question" to prop("STRING", "Question ou détail à observer sur la capture d'écran."))))
            .put(fn("wait_for", "Attend qu'un texte apparaisse à l'écran.", obj("text" to prop("STRING", "Texte attendu."), "timeout_ms" to prop("INTEGER", "Délai max ms.")), listOf("text")))
            .put(fn("run_agent_goal", "Lance le mode agent multi-étapes (max 25 étapes, bulle flottante STOP) pour accomplir une tâche à l'écran.", obj("goal" to prop("STRING", "Objectif clair à accomplir sur le téléphone.")), listOf("goal")))
    }

    private fun fn(name: String, description: String, properties: JSONObject, required: List<String> = emptyList()): JSONObject {
        val params = JSONObject().put("type", "OBJECT").put("properties", properties)
        if (required.isNotEmpty()) params.put("required", JSONArray(required))
        return JSONObject().put("name", name).put("description", description).put("parameters", params)
    }

    private fun obj(vararg pairs: Pair<String, JSONObject>): JSONObject {
        return JSONObject().apply { pairs.forEach { (k, v) -> put(k, v) } }
    }

    private fun prop(type: String, description: String): JSONObject {
        return JSONObject().put("type", type).put("description", description)
    }
}
