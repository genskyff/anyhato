package dev.binwalker.anyhato.data

import android.database.sqlite.SQLiteDatabase
import dev.binwalker.anyhato.forward.LogDetails
import dev.binwalker.anyhato.forward.Sim
import dev.binwalker.anyhato.forward.SmsDetails

internal fun upgradeLegacyHistory(
    db: SQLiteDatabase,
    oldVersion: Int,
    onCreate: (SQLiteDatabase) -> Unit,
    encode: (LogDetails) -> String,
) {
    if (oldVersion < 2) {
        db.execSQL("ALTER TABLE delivery ADD COLUMN channel_id TEXT")
        db.execSQL("ALTER TABLE delivery ADD COLUMN sms_time INTEGER")
        db.execSQL("ALTER TABLE delivery ADD COLUMN zone TEXT")
        db.execSQL("ALTER TABLE delivery ADD COLUMN started INTEGER")
        db.execSQL("ALTER TABLE delivery DROP COLUMN detail")
        db.execSQL("ALTER TABLE delivery DROP COLUMN fix")
        // 将旧版中文错误转为可本地化的错误码。
        db.execSQL(
            """UPDATE delivery SET reason = CASE reason
            WHEN '网络连接超时' THEN 'timeout'
            WHEN 'Bot Token 无效' THEN 'telegram.token'
            WHEN '无法访问目标会话' THEN 'telegram.chat'
            WHEN 'Telegram 服务暂时不可用' THEN 'telegram.service'
            ELSE 'unavailable' END WHERE reason IS NOT NULL""",
        )
        db.execSQL("UPDATE delivery SET carrier = '' WHERE carrier = '未知运营商'")
        db.execSQL("UPDATE delivery SET sender = '' WHERE sender = '未知发送方'")
        db.execSQL(
            "UPDATE delivery SET target = substr(target, 4) WHERE target LIKE '会话 ••••%'",
        )
    }
    if (oldVersion < 3) db.execSQL("ALTER TABLE delivery ADD COLUMN receiver TEXT")
    if (oldVersion < 4) db.execSQL("ALTER TABLE delivery ADD COLUMN sender_slot INTEGER")
    if (oldVersion >= 5) return
    db.execSQL("ALTER TABLE delivery RENAME TO sms_delivery")
    onCreate(db)
    db.compileStatement(
            """INSERT INTO delivery (id, metadata, received, channel, target, finished, reason, channel_id, zone, started)
        SELECT id, ?, received, channel, target, finished, reason, channel_id, zone, started
        FROM sms_delivery WHERE id = ?""",
        )
        .use { insert ->
            db.rawQuery(
                    "SELECT id, sender, sim, carrier, embedded, sms_time, receiver, sender_slot FROM sms_delivery",
                    null,
                )
                .use { rows ->
                    while (rows.moveToNext()) {
                        val details =
                            SmsDetails(
                                rows.getString(1),
                                Sim(
                                    if (rows.isNull(2)) null else rows.getInt(2),
                                    rows.getString(3),
                                    rows.getInt(4) == 1,
                                ),
                                if (rows.isNull(5)) null else rows.getLong(5),
                                rows.getString(6),
                                if (rows.isNull(7)) null else rows.getInt(7),
                            )
                        insert.bindString(
                            1,
                            encode(details),
                        )
                        insert.bindLong(2, rows.getLong(0))
                        check(insert.executeInsert() == rows.getLong(0))
                    }
                }
        }
    db.execSQL("DROP TABLE sms_delivery")
}
