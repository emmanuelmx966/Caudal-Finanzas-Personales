package com.caudal.emmanuelmx.di

import android.content.Context
import androidx.credentials.CredentialManager
import com.caudal.emmanuelmx.R
import com.caudal.emmanuelmx.data.AccountRepository
import com.caudal.emmanuelmx.data.BudgetRepository
import com.caudal.emmanuelmx.data.PlanningRepository
import com.caudal.emmanuelmx.data.ProfileRepository
import com.caudal.emmanuelmx.data.SecurityPreferences
import com.caudal.emmanuelmx.data.TransactionRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Segregated infrastructure module providing Firebase, Credential Manager, and local security services.
 */
@Module
@InstallIn(SingletonComponent::class)
object InfrastructureModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth

    @Provides
    @Singleton
    fun provideFirebaseFirestore(
        @ApplicationContext context: Context
    ): FirebaseFirestore {
        val databaseId = context.getString(R.string.firestore_database_id)
        return FirebaseFirestore.getInstance(databaseId)
    }

    @Provides
    @Singleton
    fun provideCredentialManager(
        @ApplicationContext context: Context
    ): CredentialManager = CredentialManager.create(context)

    @Provides
    @Singleton
    fun provideSecurityPreferences(
        @ApplicationContext context: Context
    ): SecurityPreferences = SecurityPreferences(context)

    @Provides
    @Singleton
    fun provideConnectivityObserver(
        @ApplicationContext context: Context
    ): com.caudal.emmanuelmx.data.ConnectivityObserver =
        com.caudal.emmanuelmx.data.ConnectivityObserver(context)

    @Provides
    @Singleton
    fun provideOfflineSyncQueue(
        @ApplicationContext context: Context
    ): com.caudal.emmanuelmx.data.OfflineSyncQueue =
        com.caudal.emmanuelmx.data.OfflineSyncQueue(context)

    @Provides
    @Singleton
    fun provideNotificationStore(
        @ApplicationContext context: Context
    ): com.caudal.emmanuelmx.notifications.NotificationStore =
        com.caudal.emmanuelmx.notifications.NotificationStore(context)

    @Provides
    @Singleton
    fun provideExchangeRateStore(
        @ApplicationContext context: Context
    ): com.caudal.emmanuelmx.data.ExchangeRateStore =
        com.caudal.emmanuelmx.data.ExchangeRateStore(context)

    @Provides
    @Singleton
    fun provideCaudalDatabase(
        @ApplicationContext context: Context
    ): com.caudal.emmanuelmx.data.local.CaudalDatabase =
        com.caudal.emmanuelmx.data.local.CaudalDatabase.build(context)

    @Provides
    @Singleton
    fun provideLocalFinanceCache(
        db: com.caudal.emmanuelmx.data.local.CaudalDatabase
    ): com.caudal.emmanuelmx.data.local.LocalFinanceCache =
        com.caudal.emmanuelmx.data.local.LocalFinanceCache(db)

    @Provides
    @Singleton
    fun provideGoogleDriveBackupService(
        @ApplicationContext context: Context
    ): com.caudal.emmanuelmx.data.GoogleDriveBackupService =
        com.caudal.emmanuelmx.data.GoogleDriveBackupService(context)
}

/**
 * Segregated domain repository binding module enforcing Dependency Inversion (DIP).
 *
 * Fase 0 / Tarea 0.1: the five contracts now bind to the offline-first decorator
 * (CachedFinanceRepository). FinanceRepository remains the hardened remote
 * implementation it delegates to — no repository contract changed.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindProfileRepository(impl: com.caudal.emmanuelmx.data.CachedFinanceRepository): ProfileRepository

    @Binds
    @Singleton
    abstract fun bindAccountRepository(impl: com.caudal.emmanuelmx.data.CachedFinanceRepository): AccountRepository

    @Binds
    @Singleton
    abstract fun bindTransactionRepository(impl: com.caudal.emmanuelmx.data.CachedFinanceRepository): TransactionRepository

    @Binds
    @Singleton
    abstract fun bindBudgetRepository(impl: com.caudal.emmanuelmx.data.CachedFinanceRepository): BudgetRepository

    @Binds
    @Singleton
    abstract fun bindPlanningRepository(impl: com.caudal.emmanuelmx.data.CachedFinanceRepository): PlanningRepository
}
