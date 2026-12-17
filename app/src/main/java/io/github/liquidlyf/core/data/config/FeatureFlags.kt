package io.github.liquidlyf.core.data.config

import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.liquidlyf.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/** Switches the maintainer can flip in Remote Config without a release (doc 10, saver mode). */
interface FeatureFlags {
    /** Find donors (6.1). Off in saver mode, when the free read budget runs low. */
    suspend fun donorSearchEnabled(): Boolean

    /**
     * Plan 9.4's emergency switch (`force_update_below_version_code`): every version below it gets
     * the blocking "Please update" screen, as below update.json's minSupportedVersionCode. 0 = off.
     */
    suspend fun forceUpdateBelowVersionCode(): Int = 0
}

/** Dev and prod. A key that isn't set in the console counts as "on". Any error too: fail open. */
class RemoteConfigFeatureFlags @Inject constructor() : FeatureFlags {
    override suspend fun donorSearchEnabled(): Boolean = flag(DONOR_SEARCH_ENABLED)

    /**
     * Unset, or any error: 0 (off). A switch that can lock people out must fail closed. D's §40 b:
     * it answers at once from the last fetched value, so the stored update.json decides without
     * waiting for the network; a fetch goes on in the background, for the next open or return.
     */
    override suspend fun forceUpdateBelowVersionCode(): Int = try {
        val config = Firebase.remoteConfig
        config.fetchAndActivate() // not awaited (throttled by the SDK)
        val value = config.getValue(FORCE_UPDATE_BELOW)
        if (value.source == FirebaseRemoteConfig.VALUE_SOURCE_STATIC) 0 else value.asLong().coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        0
    }

    private suspend fun flag(key: String): Boolean = try {
        val config = Firebase.remoteConfig
        runCatching { config.fetchAndActivate().await() } // throttled by the SDK (12 h by default)
        val value = config.getValue(key)
        value.source == FirebaseRemoteConfig.VALUE_SOURCE_STATIC || value.asBoolean()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        true
    }

    private companion object {
        const val DONOR_SEARCH_ENABLED = "donor_search_enabled"
        const val FORCE_UPDATE_BELOW = "force_update_below_version_code"
    }
}

@Module
@InstallIn(SingletonComponent::class)
object FeatureFlagsModule {
    /** The demo flavor has no Remote Config: everything is on. */
    @Provides
    fun flags(remote: dagger.Lazy<RemoteConfigFeatureFlags>): FeatureFlags =
        if (BuildConfig.USE_FIREBASE_EMULATOR) {
            object : FeatureFlags {
                override suspend fun donorSearchEnabled() = true
            }
        } else {
            remote.get()
        }
}
