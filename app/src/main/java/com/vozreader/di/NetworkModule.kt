package com.vozreader.di

import com.vozreader.BuildConfig
import com.vozreader.data.local.AndroidKeystoreCryptoManager
import com.vozreader.data.local.AppearancePreferencesRepository
import com.vozreader.data.local.CookieStorage
import com.vozreader.data.local.CryptoManager
import com.vozreader.data.local.DataStoreAppearancePreferencesRepository
import com.vozreader.data.local.DataStoreCookieStorage
import com.vozreader.data.local.DataStoreNetworkPreferencesRepository
import com.vozreader.data.local.NetworkPreferencesRepository
import com.vozreader.data.network.AndroidUserAgentProvider
import com.vozreader.data.network.AndroidWebViewCookieBridge
import com.vozreader.data.network.CloudflareChallengeCoordinator
import com.vozreader.data.network.CloudflareInterceptor
import com.vozreader.data.network.CookieSyncManager
import com.vozreader.data.network.DohConfig
import com.vozreader.data.network.DynamicDns
import com.vozreader.data.network.PersistentCookieJar
import com.vozreader.data.network.UserAgentInterceptor
import com.vozreader.data.network.UserAgentProvider
import com.vozreader.data.network.VozClient
import com.vozreader.data.network.WebViewCookieBridge
import com.vozreader.data.repository.AuthRepository
import com.vozreader.data.repository.DefaultAuthRepository
import com.vozreader.data.repository.DefaultForumRepository
import com.vozreader.data.repository.DefaultImgurAlbumRepository
import com.vozreader.data.repository.DefaultInboxRepository
import com.vozreader.data.repository.DefaultInteractionRepository
import com.vozreader.data.repository.DefaultSearchRepository
import com.vozreader.data.repository.DefaultUserDataRepository
import com.vozreader.data.repository.ForumRepository
import com.vozreader.data.repository.ImgurAlbumRepository
import com.vozreader.data.repository.InboxRepository
import com.vozreader.data.repository.InteractionRepository
import com.vozreader.data.repository.SearchRepository
import com.vozreader.data.repository.UserDataRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class LocalBindingModule {

    @Binds
    @Singleton
    abstract fun bindNetworkPreferencesRepository(
        impl: DataStoreNetworkPreferencesRepository,
    ): NetworkPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAppearancePreferencesRepository(
        impl: DataStoreAppearancePreferencesRepository,
    ): AppearancePreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        impl: DefaultAuthRepository,
    ): AuthRepository

    @Binds
    @Singleton
    abstract fun bindForumRepository(
        impl: DefaultForumRepository,
    ): ForumRepository

    @Binds
    @Singleton
    abstract fun bindInteractionRepository(
        impl: DefaultInteractionRepository,
    ): InteractionRepository

    @Binds
    @Singleton
    abstract fun bindInboxRepository(
        impl: DefaultInboxRepository,
    ): InboxRepository

    @Binds
    @Singleton
    abstract fun bindUserDataRepository(
        impl: DefaultUserDataRepository,
    ): UserDataRepository

    @Binds
    @Singleton
    abstract fun bindSearchRepository(
        impl: DefaultSearchRepository,
    ): SearchRepository

    @Binds
    @Singleton
    abstract fun bindCryptoManager(
        impl: AndroidKeystoreCryptoManager,
    ): CryptoManager

    @Binds
    @Singleton
    abstract fun bindCookieStorage(
        impl: DataStoreCookieStorage,
    ): CookieStorage

    @Binds
    @Singleton
    abstract fun bindUserAgentProvider(
        impl: AndroidUserAgentProvider,
    ): UserAgentProvider
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideWebViewCookieBridge(): WebViewCookieBridge = AndroidWebViewCookieBridge()

    @Provides
    @Singleton
    fun providePersistentCookieJar(
        cookieStorage: CookieStorage,
        cryptoManager: CryptoManager,
    ): PersistentCookieJar = PersistentCookieJar(
        storage = cookieStorage,
        cryptoManager = cryptoManager,
    )

    @Provides
    @Singleton
    fun provideCookieSyncManager(
        cookieJar: PersistentCookieJar,
        webViewCookieBridge: WebViewCookieBridge,
    ): CookieSyncManager = CookieSyncManager(
        cookieJar = cookieJar,
        webViewBridge = webViewCookieBridge,
    )

    @Provides
    @Singleton
    fun provideDynamicDns(
        preferencesRepository: NetworkPreferencesRepository,
    ): Dns {
        val bootstrapClient = DohConfig.createBootstrapClient()
        return DynamicDns(
            preferencesRepository = preferencesRepository,
            cloudflareDns = DohConfig.createCloudflareDns(bootstrapClient),
            googleDns = DohConfig.createGoogleDns(bootstrapClient),
            systemDns = Dns.SYSTEM,
        )
    }

    @Provides
    @Singleton
    fun provideUserAgentInterceptor(
        userAgentProvider: UserAgentProvider,
    ): UserAgentInterceptor = UserAgentInterceptor(userAgentProvider)

    @Provides
    @Singleton
    fun provideCloudflareInterceptor(): CloudflareInterceptor = CloudflareInterceptor()

    @Provides
    @Singleton
    fun provideOkHttpClient(
        dns: Dns,
        cookieJar: PersistentCookieJar,
        userAgentInterceptor: UserAgentInterceptor,
        cloudflareInterceptor: CloudflareInterceptor,
        @Suppress("UNUSED_PARAMETER") cookieSyncManager: CookieSyncManager,
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .dns(dns)
            .cookieJar(cookieJar)
            .addInterceptor(userAgentInterceptor)
            .addInterceptor(cloudflareInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)

        if (BuildConfig.DEBUG) {
            val logger = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Cookie")
                redactHeader("Set-Cookie")
                redactHeader("Authorization")
            }
            builder.addInterceptor(logger)
        }

        return builder.build()
    }

    @Provides
    @Singleton
    fun provideVozClient(
        okHttpClient: OkHttpClient,
        challengeCoordinator: CloudflareChallengeCoordinator,
        cookieSyncManager: CookieSyncManager,
    ): VozClient = VozClient(
        okHttpClient = okHttpClient,
        challengeCoordinator = challengeCoordinator,
        cookieSyncManager = cookieSyncManager,
    )

    @Provides
    @Singleton
    fun provideImgurAlbumRepository(
        okHttpClient: OkHttpClient,
    ): ImgurAlbumRepository = DefaultImgurAlbumRepository(
        okHttpClient = okHttpClient,
    )

    @Provides
    @Singleton
    fun provideAppUpdateRepository(
        dns: Dns,
    ): com.vozreader.data.repository.AppUpdateRepository {
        val updateClient = OkHttpClient.Builder()
            .dns(dns)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        return com.vozreader.data.repository.GitHubAppUpdateRepository(
            okHttpClient = updateClient,
        )
    }
}
