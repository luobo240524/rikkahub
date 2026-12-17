package me.rerere.rikkahub.data.world

import kotlinx.serialization.Serializable

/** 已放归宠物的纪念卡记录(按助手存 filesDir/world_released/<assistantId>.json,免 DB 迁移) */
@Serializable
data class ReleasedPetRecord(
    val id: String,
    val species: String,
    val name: String,
    val gender: String = "girl",
    val isGolden: Boolean = false,
    val stage: Int = 0,
    val stageName: String = "",
    val growth: Int = 0,
    val days: Int = 0,
    val origin: String? = null,
    val habitat: String = "forest",
    val word: String = "",
    val releasedAt: Long = 0L,
)

/** 页面用放归记录(补上展示了需要的物种中文名/栖息地中文名) */
@Serializable
data class PageReleasedPet(
    val id: String,
    val name: String,
    val species: String,
    val speciesKind: String,
    val gender: String,
    val genderLabel: String,
    val isGolden: Boolean,
    val stageName: String,
    val habitat: String,
    val habitatName: String,
    val word: String,
    val releasedAt: Long,
)

fun ReleasedPetRecord.toPageReleasedPet(): PageReleasedPet = PageReleasedPet(
    id = id,
    name = name,
    species = species,
    speciesKind = WorldConstants.PET_KINDS[species] ?: species,
    gender = gender,
    genderLabel = if (gender == "girl") "小妹妹" else "小弟弟",
    isGolden = isGolden,
    stageName = stageName.ifBlank { WorldConstants.petStageName(stage) },
    habitat = habitat,
    habitatName = WorldConstants.habitatName(habitat),
    word = word.ifBlank { WorldConstants.defaultReleaseWord(species) },
    releasedAt = releasedAt,
)
