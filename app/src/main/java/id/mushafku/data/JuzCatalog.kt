package id.mushafku.data

data class JuzEntry(
    val number: Int,
    val startSurah: Int,
    val startAyat: Int,
    val label: String,
    val expectedLatinPrefix: String,
)

/**
 * Canonical 30 Juz boundaries following Mushaf Standar Indonesia (Kemenag RI / Funun al-Afnan).
 * Differs from Mushaf Madinah at Juz 4 (3:92), 7 (5:83), 11 (9:94), 14 (15:2), 20 (27:60), 21 (29:45), and 23 (36:22).
 */
object JuzCatalog {
    val all: List<JuzEntry> = listOf(
        JuzEntry(1, 1, 1, "Alif Lam Mim", "Bismill"),
        JuzEntry(2, 2, 142, "Sayaqul", "Say"),
        JuzEntry(3, 2, 253, "Tilkar Rusul", "Tilkar"),
        JuzEntry(4, 3, 92, "Lan Tanalu", "Lan tan"),
        JuzEntry(5, 4, 24, "Wal Muhsanat", "Wal-mu"),
        JuzEntry(6, 4, 148, "La Yuhibbullah", "L"),
        JuzEntry(7, 5, 83, "Wa Idza Sami'u", "Wa i"),
        JuzEntry(8, 6, 111, "Wa Lau Annana", "Wa lau"),
        JuzEntry(9, 7, 88, "Qalal Mala'u", "Q"),
        JuzEntry(10, 8, 41, "Wa'lamu", "Wa"),
        JuzEntry(11, 9, 94, "Ya'tadzirun", "Ya"),
        JuzEntry(12, 11, 6, "Wa Ma Min Dabbah", "Wa m"),
        JuzEntry(13, 12, 53, "Wa Ma Ubarri'u", "Wa m"),
        JuzEntry(14, 15, 2, "Rubama", "Rubam"),
        JuzEntry(15, 17, 1, "Subhanalladzi", "Sub"),
        JuzEntry(16, 18, 75, "Qala Alam", "Q"),
        JuzEntry(17, 21, 1, "Iqtaraba", "Iqtaraba"),
        JuzEntry(18, 23, 1, "Qad Aflaha", "Qad afla"),
        JuzEntry(19, 25, 21, "Wa Qalalladzina", "Wa q"),
        JuzEntry(20, 27, 60, "Amman Khalaqa", "Am man"),
        JuzEntry(21, 29, 45, "Utlu Ma Uhiya", "Utlu"),
        JuzEntry(22, 33, 31, "Wa Man Yaqnut", "Wa may"),
        JuzEntry(23, 36, 22, "Wa Ma Liya", "Wa m"),
        JuzEntry(24, 39, 32, "Fa Man Azhlamu", "Faman"),
        JuzEntry(25, 41, 47, "Ilaihi Yuraddu", "Ilaihi"),
        JuzEntry(26, 46, 1, "Ha Mim", "Ḥā m"),
        JuzEntry(27, 51, 31, "Qala Fama Khatbukum", "Q"),
        JuzEntry(28, 58, 1, "Qad Sami'allah", "Qad sami"),
        JuzEntry(29, 67, 1, "Tabarakalladzi", "Tab"),
        JuzEntry(30, 78, 1, "Amma", "‘Amma"),
    )
}
