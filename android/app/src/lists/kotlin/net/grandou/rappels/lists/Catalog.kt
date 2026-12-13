package net.grandou.rappels.lists

import net.grandou.rappels.data.IntervalUnit.MONTH
import net.grandou.rappels.data.IntervalUnit.WEEK
import net.grandou.rappels.data.IntervalUnit.YEAR
import net.grandou.rappels.lists.StockUse.ALWAYS
import net.grandou.rappels.lists.StockUse.OPTIONAL

/**
 * The reminder lists of this build, written by hand. Rhythms are common ones, to be adjusted by the user. Nothing
 * about taking or giving a medication: how often is not the app's to say. Icons are keys of the library.
 */
fun reminderLists(): List<ReminderList> = CATALOG

private fun list(key: String, label: String, words: List<String>, vararg reminders: ReminderTemplate, icons: List<String> = listOf(key)) =
    ReminderList(key, label, icons, words, reminders.toList())

private fun every(n: Int, period: net.grandou.rappels.data.IntervalUnit, name: String, icon: String) =
    ReminderTemplate(name, icon, n, period)

private val CATALOG = listOf(
    list(
        "coffee_maker", "Cafetière", listOf("cafetière", "machine à café", "expresso"),
        ReminderTemplate("Changer le filtre de la cafetière", "water_filter", 1, MONTH, "filtre", OPTIONAL),
        every(3, MONTH, "Détartrer la cafetière", "coffee_maker"),
        ReminderTemplate("Dosettes de café", "coffee", unit = "dosette", stock = ALWAYS, alert = 10),
        icons = listOf("coffee_maker", "coffee"),
    ),
    list(
        "water_filter", "Carafe filtrante", listOf("carafe", "carafe filtrante", "filtre à eau"),
        ReminderTemplate("Changer la cartouche de la carafe", "water_filter", 1, MONTH, "cartouche", OPTIONAL),
        every(2, WEEK, "Laver la carafe", "water_glass"),
    ),
    list(
        "vacuum", "Aspirateur", listOf("aspirateur"),
        every(1, MONTH, "Nettoyer le filtre de l'aspirateur", "vacuum"),
        ReminderTemplate("Sacs d'aspirateur", "bin", unit = "sac", stock = ALWAYS, alert = 1),
        icons = listOf("vacuum", "robot_vacuum"),
    ),
    list(
        "washing_machine", "Lave-linge", listOf("lave-linge", "machine à laver"),
        every(1, MONTH, "Nettoyer le filtre du lave-linge", "washing_machine"),
        every(3, MONTH, "Détartrer le lave-linge", "washing_machine"),
        ReminderTemplate("Lessive", "detergent", unit = "dose", stock = ALWAYS, alert = 5),
    ),
    list(
        "dishwasher", "Lave-vaisselle", listOf("lave-vaisselle"),
        every(1, MONTH, "Nettoyer le filtre du lave-vaisselle", "dishwasher"),
        ReminderTemplate("Sel pour lave-vaisselle", "salt", unit = "kg", stock = ALWAYS, alert = 1),
        ReminderTemplate("Pastilles de lave-vaisselle", "cleaning", unit = "pastille", stock = ALWAYS, alert = 5),
    ),
    list(
        "dog", "Chien", listOf("chien"),
        every(1, WEEK, "Brosser le chien", "dog"),
        every(1, YEAR, "Visite chez le vétérinaire (chien)", "dog"),
        ReminderTemplate("Croquettes du chien", "pet_food", unit = "kg", stock = ALWAYS, alert = 2),
    ),
    list(
        "cat", "Chat", listOf("chat"),
        every(1, WEEK, "Changer la litière", "cat"),
        every(1, YEAR, "Visite chez le vétérinaire (chat)", "cat"),
        ReminderTemplate("Croquettes du chat", "pet_food", unit = "kg", stock = ALWAYS, alert = 1),
    ),
    list(
        "aquarium", "Aquarium", listOf("aquarium", "poisson"),
        every(2, WEEK, "Changer une partie de l'eau de l'aquarium", "aquarium"),
        every(1, MONTH, "Nettoyer le filtre de l'aquarium", "water_filter"),
        icons = listOf("aquarium", "fish"),
    ),
    list(
        "plant", "Plantes", listOf("plante", "plante verte"),
        every(1, WEEK, "Arroser les plantes", "watering"),
        every(1, MONTH, "Mettre de l'engrais", "plant"),
        every(1, YEAR, "Rempoter les plantes", "plant"),
        icons = listOf("plant", "cactus", "flower"),
    ),
    list(
        "car", "Voiture", listOf("voiture", "automobile"),
        every(1, MONTH, "Vérifier la pression des pneus", "tire"),
        every(1, MONTH, "Vérifier le niveau d'huile", "oil"),
        every(1, YEAR, "Révision de la voiture", "car_service"),
    ),
    list(
        "bicycle", "Vélo", listOf("vélo", "bicyclette"),
        every(2, WEEK, "Gonfler les pneus du vélo", "bicycle"),
        every(1, MONTH, "Graisser la chaîne du vélo", "oil"),
    ),
    list(
        "lenses", "Lentilles de contact", listOf("lentilles", "lentilles de contact"),
        ReminderTemplate("Changer de lentilles", "eye", 1, MONTH, "paire", OPTIONAL),
        every(3, MONTH, "Changer l'étui à lentilles", "eye"),
        icons = listOf("eye"),
    ),
    list(
        "toothbrush", "Brosse à dents", listOf("brosse à dents"),
        ReminderTemplate("Changer de brosse à dents", "toothbrush", 3, MONTH, "brosse", OPTIONAL),
    ),
    list(
        "smoke_detector", "Détecteur de fumée", listOf("détecteur de fumée"),
        every(1, MONTH, "Tester le détecteur de fumée", "smoke_detector"),
        ReminderTemplate("Changer la pile du détecteur de fumée", "battery", 1, YEAR, "pile", OPTIONAL),
    ),
    list(
        "air_conditioner", "Climatiseur", listOf("climatiseur", "climatisation", "clim"),
        every(1, MONTH, "Nettoyer le filtre du climatiseur", "air_filter"),
        every(1, YEAR, "Entretien du climatiseur", "air_conditioner"),
    ),
)
