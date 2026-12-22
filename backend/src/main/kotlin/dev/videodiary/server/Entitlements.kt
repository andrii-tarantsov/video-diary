package dev.videodiary.server

/**
 * What an account may use: an override for the account, else the published default plan. Subscriptions join here
 * when purchases are implemented (design document, section 12).
 */
object Entitlements {
    const val CLOUD_SYNC = "cloud_sync"
    const val AI_PROCESSING = "ai_processing"

    /** SQL condition: is the feature [key] available to the account [account]? Both are SQL expressions. */
    fun condition(account: String, key: String) = """
        coalesce(
            (SELECT o.value FROM entitlement_overrides o WHERE o.account_id = $account AND o.feature_key = $key
                AND (o.until IS NULL OR o.until > now())),
            (SELECT pf.value FROM plan_features pf
                JOIN plan_versions pv ON pv.id = pf.plan_version_id AND pv.status = 'published'
                JOIN plans p ON p.code = pv.plan_code AND p.is_default
                WHERE pf.feature_key = $key ORDER BY pv.version DESC LIMIT 1),
            0) > 0
    """
}
