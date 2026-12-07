package com.kritarth.clarity.data.repository

import com.kritarth.clarity.data.db.ClarityDatabase
import com.kritarth.clarity.domain.model.NotificationKind
import com.kritarth.clarity.domain.repository.NotificationLedger
import java.time.LocalDate

/** [NotificationLedger] in the encrypted database: one row per (kind, day), claimed atomically. */
class NotificationLedgerImpl(private val database: ClarityDatabase) : NotificationLedger {

    override suspend fun tryClaim(kind: NotificationKind, day: LocalDate): Boolean =
        database.write { db -> database.ledger.tryClaim(db, kind, day) }

    override suspend fun prune(beforeInclusive: LocalDate) {
        database.write { db -> database.ledger.deleteOnOrBefore(db, beforeInclusive) }
    }
}
