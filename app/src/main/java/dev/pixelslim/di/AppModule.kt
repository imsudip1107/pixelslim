package dev.pixelslim.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.cleancompress.ImageCompressor
import dev.pixelslim.data.repository.CompressionRepository
import dev.pixelslim.data.repository.EngineCompressionRepository
import dev.pixelslim.data.repository.InMemorySettingsRepository
import dev.pixelslim.data.repository.SettingsRepository
import javax.inject.Singleton

/**
 * Application-wide Hilt dependency injection bindings.
 *
 * Connects the clean-room [ImageCompressor] engine from `:image-compressor` directly
 * to [EngineCompressionRepository] and injects it into ViewModels.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindCompressionRepository(
        impl: EngineCompressionRepository,
    ): CompressionRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(
        impl: InMemorySettingsRepository,
    ): SettingsRepository

    companion object {
        @Provides
        @Singleton
        fun provideImageCompressor(
            @ApplicationContext context: Context,
        ): ImageCompressor = ImageCompressor.create(context)
    }
}
