package io.github.fredfokan.cleaner

/**
 * Applis préinstallées qu'on peut retirer (pm uninstall --user 0, donc restaurables
 * depuis l'onglet RETIRÉES). SAFE = sans effet de bord connu ; OPTION = selon l'usage.
 */
enum class Risk(val label: String) { SAFE("SÛR"), OPTION("SI INUTILISÉ") }

data class Bloat(val desc: String, val risk: Risk)

object BloatList {
    private fun s(d: String) = Bloat(d, Risk.SAFE)
    private fun o(d: String) = Bloat(d, Risk.OPTION)

    val map: Map<String, Bloat> = mapOf(
        // --- Samsung : Bixby ---
        "com.samsung.android.bixby.agent" to o("Bixby Voice, l'assistant vocal Samsung"),
        "com.samsung.android.bixby.wakeup" to o("Réveil vocal « Hi Bixby »"),
        "com.samsung.android.bixbyvision.framework" to o("Moteur de Bixby Vision"),
        "com.samsung.android.visionintelligence" to o("Bixby Vision (reconnaissance via l'appareil photo)"),
        "com.samsung.android.app.spage" to s("Samsung Free / Bixby Home, le panneau d'actus à gauche"),
        "com.samsung.android.svoiceime" to o("Saisie vocale Samsung (Gboard a la sienne)"),
        // --- Samsung : AR / gadgets ---
        "com.samsung.android.arzone" to s("AR Zone"),
        "com.samsung.android.ardrawing" to s("AR Doodle"),
        "com.samsung.android.aremoji" to s("AR Emoji"),
        "com.samsung.android.aremojieditor" to s("Éditeur d'AR Emoji"),
        "com.sec.android.mimage.avatarstickers" to s("Stickers d'avatar AR Emoji"),
        "com.samsung.android.app.camera.sticker.facearavatar.preload" to s("Stickers AR de l'appareil photo"),
        "com.samsung.android.livestickers" to s("Live stickers"),
        "com.samsung.android.stickercenter" to o("Centre de stickers (claviers/appareil photo)"),
        "com.samsung.android.service.livedrawing" to s("Message animé (Live message)"),
        // --- Samsung : services ---
        "com.samsung.android.tvplus" to s("Samsung TV Plus, chaînes gratuites avec pub"),
        "com.samsung.android.app.tips" to s("Astuces Samsung"),
        "com.samsung.sree" to s("Samsung Global Goals"),
        "com.samsung.android.kidsinstaller" to s("Installeur de Samsung Kids"),
        "com.samsung.android.app.parentalcare" to o("Contrôle parental Samsung"),
        "com.samsung.android.mateagent" to s("Galaxy Friends"),
        "com.samsung.android.voc" to o("Samsung Members (support, diagnostics)"),
        "com.samsung.android.ipsgeofence" to s("Visit In (notifications selon les lieux)"),
        "com.samsung.android.privateshare" to s("Private Share"),
        "com.samsung.android.coldwalletservice" to s("Samsung Blockchain Keystore"),
        "com.samsung.android.da.daagent" to o("Double messagerie (2 comptes WhatsApp…)"),
        "com.samsung.android.service.peoplestripe" to s("Panneau Edge « Contacts »"),
        "com.samsung.android.app.watchmanagerstub" to o("Raccourci Galaxy Wearable (montres)"),
        "com.samsung.android.oneconnect" to o("SmartThings (objets connectés)"),
        "com.samsung.android.ststub" to o("Raccourci SmartThings"),
        "com.sec.android.easyMover" to o("Smart Switch (transfert depuis un ancien tél.)"),
        "com.samsung.android.smartswitchassistant" to o("Assistant Smart Switch"),
        "com.samsung.android.game.gamehome" to o("Game Launcher"),
        "com.samsung.android.game.gametools" to o("Game Booster (outils en jeu)"),
        "com.samsung.android.app.routines" to o("Modes et routines"),
        "com.samsung.android.forest" to o("Bien-être numérique version Samsung"),
        "com.samsung.android.spay" to o("Samsung Wallet / Pay"),
        "com.sec.android.app.sbrowser" to o("Samsung Internet"),
        "com.samsung.android.app.notes" to o("Samsung Notes"),
        "com.samsung.android.shealth" to o("Samsung Health"),
        "com.sec.android.app.shealth" to o("Samsung Health"),
        "com.samsung.android.calendar" to o("Agenda Samsung (si tu utilises Google Agenda)"),
        "com.samsung.android.email.provider" to o("E-mail Samsung (si tu utilises Gmail)"),
        "com.hiya.star" to o("Smart Call (identification d'appels par Hiya)"),
        // --- Préinstallées tierces ---
        "com.facebook.appmanager" to s("Gestionnaire de mises à jour Meta préinstallé"),
        "com.facebook.services" to s("Services Meta préinstallés"),
        "com.facebook.system" to s("Installeur Meta préinstallé"),
        "com.netflix.partner.activation" to s("Activation partenaire Netflix"),
        "com.microsoft.skydrive" to o("OneDrive"),
        "com.microsoft.appmanager" to o("Lien avec Windows"),
        "com.linkedin.android" to o("LinkedIn préinstallé"),
        "com.spotify.music" to o("Spotify"),
        // --- Google ---
        "com.google.android.apps.tachyon" to o("Google Meet (ex-Duo)"),
        "com.google.android.apps.youtube.music" to o("YouTube Music"),
        "com.google.android.videos" to s("Google TV (films et séries)"),
        "com.google.android.apps.books" to o("Google Play Livres"),
        "com.google.android.feedback" to s("Envoi de rapports de plantage Google"),
        "com.google.android.printservice.recommendation" to s("Suggestions de services d'impression"),
        "com.google.android.apps.photos" to o("Google Photos"),
        "com.google.android.apps.docs" to o("Google Drive"),
    )
}
