package br.com.frenchdiag.gauge

import org.json.JSONArray
import org.json.JSONObject

internal data class SavedProfile(
    val id: String,
    val name: String,
    val contents: String,
    val updatedAt: Long
)

internal object ProfileStore {
    fun encode(profiles: List<SavedProfile>): String = JSONArray().also { array ->
        profiles.forEach { profile ->
            array.put(JSONObject().apply {
                put("id", profile.id)
                put("name", profile.name)
                put("contents", profile.contents)
                put("updatedAt", profile.updatedAt)
            })
        }
    }.toString()

    fun decode(encoded: String): List<SavedProfile> {
        val array = JSONArray(encoded)
        val profiles = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            SavedProfile(
                id = item.getString("id"),
                name = item.getString("name").trim().also {
                    require(it.isNotEmpty()) { "Nome de perfil vazio." }
                },
                contents = item.getString("contents"),
                updatedAt = item.getLong("updatedAt")
            )
        }
        require(profiles.map { it.id }.distinct().size == profiles.size) {
            "IDs de perfil duplicados."
        }
        return profiles
    }
}

internal fun summarizeProfileChanges(
    baseline: String?,
    current: String,
    metricNames: List<String>
): String {
    if (baseline == null) {
        return "Não há perfil de referência. Leia as configurações do Gauge antes de enviar para comparar."
    }

    fun rows(profile: String): List<List<String>> {
        val result = profile.trim().lines().map { it.trim().split(Regex("\\s+")) }
        require(result.size == 11 && result[0].size == 10 && result.drop(1).all { it.size == 23 }) {
            "Perfil inválido para comparação."
        }
        return result
    }

    val old = rows(baseline)
    val new = rows(current)
    val changes = mutableListOf<String>()
    val headerLabels = listOf(
        "Abertura DS", "Rotação", "Espelhar HUD", "Suavização",
        "Shift light", "Alerta de água", "Tema", "Borda DTC", "Shift em tela cheia"
    )
    val headerChanges = headerLabels.filterIndexed { index, _ ->
        old[0][index + 1] != new[0][index + 1]
    }
    if (headerChanges.isNotEmpty()) changes += "Preferências do Gauge: ${headerChanges.joinToString()}"

    val slotNames = listOf("Principal", "Esquerda", "Direita")
    for (screen in 1..10) {
        val oldRow = old[screen]
        val newRow = new[screen]
        val screenChanges = mutableListOf<String>()
        if (oldRow[0] != newRow[0]) screenChanges += "visibilidade"
        if (oldRow[1] != newRow[1]) screenChanges += "layout"
        for (slot in 0..2) {
            val start = 2 + slot * 7
            val changedFields = mutableListOf<String>()
            if (oldRow[start] != newRow[start]) changedFields += "métrica"
            if (oldRow[start + 1] != newRow[start + 1] || oldRow[start + 2] != newRow[start + 2]) {
                changedFields += "escala"
            }
            if (oldRow[start + 3] != newRow[start + 3]) changedFields += "cor"
            if (oldRow[start + 4] != newRow[start + 4]) changedFields += "leitura"
            if (oldRow[start + 5] != newRow[start + 5]) changedFields += "alerta"
            if (oldRow[start + 6] != newRow[start + 6]) changedFields += "limite do alerta"
            if (changedFields.isNotEmpty()) {
                val oldMetric = metricNames.getOrNull(oldRow[start].toIntOrNull() ?: -1) ?: "?"
                val newMetric = metricNames.getOrNull(newRow[start].toIntOrNull() ?: -1) ?: "?"
                val metric = if (oldMetric == newMetric) newMetric else "$oldMetric → $newMetric"
                screenChanges += "${slotNames[slot]}: $metric (${changedFields.joinToString()})"
            }
        }
        if (screenChanges.isNotEmpty()) changes += "Tela $screen: ${screenChanges.joinToString("; ")}"
    }

    return if (changes.isEmpty()) {
        "Nenhuma alteração em relação ao último perfil lido do Gauge."
    } else {
        "${changes.size} grupo(s) com alterações:\n${changes.joinToString("\n")}"
    }
}
