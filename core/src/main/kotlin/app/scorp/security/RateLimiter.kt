package app.scorp.security

/**
 * Token bucket, used to slow repeated auth attempts and provider calls so a
 * stuck retry loop cannot burn the user's API quota.
 */
class RateLimiter(
    private val capacity: Int,
    private val refillPerSecond: Double,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var tokens = capacity.toDouble()
    private var lastRefill = clock()

    @Synchronized
    fun tryAcquire(cost: Int = 1): Boolean {
        refill()
        if (tokens < cost) return false
        tokens -= cost
        return true
    }

    @Synchronized
    fun nextAvailableInMs(cost: Int = 1): Long {
        refill()
        if (tokens >= cost) return 0
        val missing = cost - tokens
        return (missing / refillPerSecond * 1000).toLong()
    }

    private fun refill() {
        val now = clock()
        val elapsed = (now - lastRefill) / 1000.0
        if (elapsed <= 0) return
        tokens = (tokens + elapsed * refillPerSecond).coerceAtMost(capacity.toDouble())
        lastRefill = now
    }
}
