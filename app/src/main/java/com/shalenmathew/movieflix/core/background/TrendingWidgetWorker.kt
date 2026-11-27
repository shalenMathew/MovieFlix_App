package com.shalenmathew.movieflix.core.background

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shalenmathew.movieflix.core.utils.Constants
import com.shalenmathew.movieflix.data.local_storage.entity.HomeFeedEntity
import com.shalenmathew.movieflix.data.model.HomeFeedResponse
import com.shalenmathew.movieflix.presentation.widget.TrendingWidgetEntryPoint
import com.shalenmathew.movieflix.presentation.widget.updateTrendingWidget
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class TrendingWidgetWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val entryPoint = EntryPointAccessors.fromApplication(
                context.applicationContext,
                TrendingWidgetEntryPoint::class.java
            )
            val remoteDataSource = entryPoint.remoteDataSource()
            val dao = entryPoint.movieDao()

            val response = remoteDataSource.getTrendingMovies()
            val newResults = response.body()?.results

            if (!newResults.isNullOrEmpty()) {
                val currentHomeFeed = try {
                    dao.readHomeFeedData()
                } catch (e: Exception) {
                    null
                }

                val newTrendingSection = HomeFeedResponse(Constants.TRENDING_MOVIES, newResults)

                val updatedEntity = if (currentHomeFeed != null) {
                    val updatedList = currentHomeFeed.homeFeedResponseList.toMutableList()
                    val index = updatedList.indexOfFirst { it.title == Constants.TRENDING_MOVIES }
                    if (index != -1) {
                        updatedList[index] = newTrendingSection
                    } else {
                        updatedList.add(newTrendingSection)
                    }
                    currentHomeFeed.copy(homeFeedResponseList = updatedList)
                } else {
                    HomeFeedEntity(
                        bannerMovies = emptyList(),
                        homeFeedResponseList = listOf(newTrendingSection)
                    )
                }

                dao.insertHomeFeedData(updatedEntity)
            }

            updateTrendingWidget(context)
            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            // Even if network fails, refresh widget with whatever is in cache
            updateTrendingWidget(context)
            Result.retry()
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "TrendingWidgetPeriodicSync"
        const val ONE_TIME_WORK_NAME = "TrendingWidgetOneTimeSync"

        fun schedulePeriodicSync(context: Context) {
            try {
                val workManager = WorkManager.getInstance(context)
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val syncRequest = PeriodicWorkRequestBuilder<TrendingWidgetWorker>(
                    6, TimeUnit.HOURS
                ).setConstraints(constraints).build()

                workManager.enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    syncRequest
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        fun syncNow(context: Context) {
            try {
                val workManager = WorkManager.getInstance(context)
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val syncRequest = OneTimeWorkRequestBuilder<TrendingWidgetWorker>()
                    .setConstraints(constraints)
                    .build()

                workManager.enqueueUniqueWork(
                    ONE_TIME_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    syncRequest
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
