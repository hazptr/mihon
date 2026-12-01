package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import mihon.domain.savedsearch.model.StoredSavedSearch

@Serializable
class BackupSavedSearch(
    @ProtoNumber(1) var sourceId: Long,
    @ProtoNumber(2) var name: String,
    @ProtoNumber(3) var query: String? = null,
    @ProtoNumber(4) var filters: String,
    @ProtoNumber(5) var isDefault: Boolean = false,
    @ProtoNumber(6) var sortOrder: Long = 0,
    @ProtoNumber(7) var hidden: Boolean = false,
)

val backupSavedSearchMapper = { savedSearch: StoredSavedSearch ->
    BackupSavedSearch(
        sourceId = savedSearch.sourceId,
        name = savedSearch.name,
        query = savedSearch.query,
        filters = savedSearch.filters,
        isDefault = savedSearch.isDefault,
        sortOrder = savedSearch.sortOrder,
        hidden = savedSearch.hidden,
    )
}
