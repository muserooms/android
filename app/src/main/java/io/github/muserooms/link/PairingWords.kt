package io.github.muserooms.link

import io.github.muserooms.R
import io.github.muserooms.base.AppTexts

/**
 * What the SDK tells while a phone pairs, in the language of the app: the SDK has these texts in Japanese only.
 * One that is not known here stays as it is.
 */
internal class PairingWords(private val texts: AppTexts) {
    fun of(said: String): String {
        if (said.startsWith(FAILED)) return texts.format(R.string.pairing_failed, said, of(said.removePrefix(FAILED)))
        plain[said]?.let { return texts.get(it, said) }
        val number = NUMBER.find(said) ?: return said
        val text = numbered[said.replaceRange(number.range, "%d")] ?: return said
        return texts.format(text, said.replace("%", "%%"), number.value.toInt())
    }

    companion object {
        /** In front of why the setup failed. */
        private const val FAILED = "設定に失敗しました。"
        private val NUMBER = Regex("[0-9]{1,9}")

        private val plain = mapOf(
            "BLEペアリング待機中（スマホの Muse アプリから追加してください）" to R.string.pairing_waiting,
            "Bluetooth の端末名を含めずにペアリングを開始します" to R.string.pairing_without_name,
            "スマホがBLE接続しました。認証を開始しています..." to R.string.pairing_connected,
            "スマホと暗号化ハンドシェイク中..." to R.string.pairing_securing,
            "Museアプリの接続確認が完了しました。認証情報を待機中..." to R.string.pairing_confirmed,
            "ペアリング完了！" to R.string.pairing_done,
            "ペアリングが完了しました" to R.string.pairing_finished,
            "ペアリング受付時間が終了しました" to R.string.pairing_time_over,
            "Bluetoothアダプターが見つかりません" to R.string.pairing_no_adapter,
            "この端末ではBLE Peripheralアドバタイズが利用できません" to R.string.pairing_no_advertising,
            "GATTサーバーの起動に失敗しました" to R.string.pairing_no_server,
            "GATTサービスを登録できませんでした" to R.string.pairing_no_service,
            "BLEアドバタイズを開始できませんでした" to R.string.pairing_not_started,
            "ネットワーク未接続です。Wi-Fi の接続を確認してください" to R.string.pairing_no_network,
            "API の名前解決に失敗しました" to R.string.pairing_api_dns,
            "API の名前解決がタイムアウトしました" to R.string.pairing_api_dns_timeout,
            "API への TCP 接続に失敗しました" to R.string.pairing_api_tcp,
            "API へのネットワーク経路がありません" to R.string.pairing_api_no_route,
            "API への TCP 接続がタイムアウトしました" to R.string.pairing_api_timeout,
            "プロキシ経由で API に接続できません" to R.string.pairing_api_proxy,
            "登録情報を保存できませんでした" to R.string.pairing_not_saved,
            "受付中に登録が変わったため設定を中止しました" to R.string.pairing_changed,
            "ペアリングの有効期限が切れました" to R.string.pairing_expired,
            "VM 取得時に TLS 接続に失敗しました" to R.string.pairing_vm_tls,
            "VM 取得先の名前解決に失敗しました" to R.string.pairing_vm_dns,
            "VM 取得がタイムアウトしました" to R.string.pairing_vm_timeout,
            "VM 取得先への TCP 接続に失敗しました" to R.string.pairing_vm_tcp,
            "VM 一覧を受信できないか、応答を読み取れませんでした" to R.string.pairing_vm_unreadable,
            "利用できる VM が見つかりませんでした" to R.string.pairing_vm_none,
        )

        /** Those with an error or HTTP status in them. */
        private val numbered = mapOf(
            "BLEアドバタイズ開始失敗 (error=%d)" to R.string.pairing_advertising_error,
            "認証またはアクセスが拒否されました（HTTP %d）" to R.string.pairing_vm_refused,
            "要求が多すぎます。時間を置いて再試行してください（HTTP %d）" to R.string.pairing_vm_too_many,
            "VM 一覧を取得できませんでした（HTTP %d）" to R.string.pairing_vm_failed,
        )

        /** Everything known here, as the SDK writes it. */
        val known: Set<String> = plain.keys + numbered.keys + FAILED
    }
}
