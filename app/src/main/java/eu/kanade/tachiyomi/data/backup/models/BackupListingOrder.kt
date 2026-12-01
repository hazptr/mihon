package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Where a source's Popular and Latest go among its saved searches, in the order space of [BackupSavedSearch.sortOrder].
 */
@Serializable
class BackupListingOrder(
    @ProtoNumber(1) var sourceId: Long,
    @ProtoNumber(2) var popular: Long,
    @ProtoNumber(3) var latest: Long,
)
