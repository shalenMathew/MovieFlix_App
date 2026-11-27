package com.shalenmathew.movieflix.presentation.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.bumptech.glide.Glide
import com.shalenmathew.movieflix.R
import com.shalenmathew.movieflix.core.background.TrendingWidgetWorker
import com.shalenmathew.movieflix.core.utils.Constants
import com.shalenmathew.movieflix.data.local_storage.MovieDao
import com.shalenmathew.movieflix.data.remote.RemoteDataSource
import com.shalenmathew.movieflix.presentation.MainActivity
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TrendingWidgetEntryPoint {
    fun movieDao(): MovieDao
    fun remoteDataSource(): RemoteDataSource
}

class RefreshTrendingAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val now = System.currentTimeMillis()
        if (now - lastRefreshTime >= COOLDOWN_MS) {
            lastRefreshTime = now
            // Non-blocking one-time sync via WorkManager
            TrendingWidgetWorker.syncNow(context)
        }
    }

    companion object {
        @Volatile
        private var lastRefreshTime = 0L
        private const val COOLDOWN_MS = 3000L // 3-second cooldown to avoid spamming
    }
}

data class TrendingWidgetItem(
    val id: Int,
    val title: String,
    val posterPath: String?,
    val rating: Double,
    val mediaType: String? = null,
    val posterBitmap: Bitmap? = null
)

class TrendingWidget : GlanceAppWidget() {

    override val sizeMode: androidx.glance.appwidget.SizeMode = androidx.glance.appwidget.SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val trendingItems = loadTrendingItems(context)

        provideContent {
            TrendingWidgetContent(context, trendingItems)
        }
    }

    private suspend fun loadTrendingItems(context: Context): List<TrendingWidgetItem> = withContext(Dispatchers.IO) {
        try {
            val entryPoint = EntryPointAccessors.fromApplication(
                context.applicationContext,
                TrendingWidgetEntryPoint::class.java
            )
            val dao = entryPoint.movieDao()
            val homeFeedEntity = try {
                dao.readHomeFeedData()
            } catch (e: Exception) {
                null
            }

            val trendingList = homeFeedEntity?.homeFeedResponseList
                ?.firstOrNull { it.title == Constants.TRENDING_MOVIES }
                ?.list ?: emptyList()

            trendingList.map { movie ->
                val mediaId = movie.id ?: -1
                val title = movie.title?.takeIf { it.isNotBlank() }
                    ?: movie.name?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.msg_no_info_available)
                val rating = movie.vote_average ?: 0.0

                val posterBitmap = try {
                    val path = movie.poster_path
                    if (!path.isNullOrBlank()) {
                        val isLocal = path.startsWith("content://") || path.count { it == '/' } > 1
                        val fullUrl = if (isLocal) path else Constants.TMDB_POSTER_IMAGE_BASE_URL_W342.plus(path)
                        withTimeoutOrNull(2500L) {
                            Glide.with(context.applicationContext)
                                .asBitmap()
                                .load(fullUrl)
                                .submit(120, 180)
                                .get()
                        }
                    } else null
                } catch (e: Exception) {
                    null
                }

                val mediaType = movie.media_type.takeIf { !it.isNullOrBlank() }
                    ?: if (!movie.name.isNullOrBlank()) "tv" else "movie"

                TrendingWidgetItem(
                    id = mediaId,
                    title = title,
                    posterPath = movie.poster_path,
                    rating = rating,
                    mediaType = mediaType,
                    posterBitmap = posterBitmap
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}

@Composable
private fun TrendingWidgetContent(context: Context, items: List<TrendingWidgetItem>) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(actionStartActivity(mainAppIntent(context)))
            .background(ColorProvider(day = Color.Black, night = Color.Black))
            .cornerRadius(16.dp)
            .padding(14.dp)
    ) {
        // Header Row
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .clickable(actionStartActivity(mainAppIntent(context))),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Trending Now",
                style = TextStyle(
                    color = ColorProvider(day = Color.White, night = Color.White),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            )

            Spacer(modifier = GlanceModifier.defaultWeight())

            Box(
                modifier = GlanceModifier
                    .size(36.dp)
                    .clickable(actionRunCallback<RefreshTrendingAction>()),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_refresh),
                    contentDescription = "Refresh Widget",
                    modifier = GlanceModifier.size(20.dp)
                )
            }
        }

        if (items.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionStartActivity(mainAppIntent(context))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No trending items cached yet.\nOpen MovieFlix to view trending!",
                    style = TextStyle(
                        color = ColorProvider(day = Color(0xFFAAAAAA), night = Color(0xFFAAAAAA)),
                        fontSize = 14.sp
                    )
                )
            }
        } else {
            LazyColumn(
                modifier = GlanceModifier
                    .fillMaxSize()
            ) {
                items(items) { item ->
                    TrendingItemRow(context, item)
                }
            }
        }
    }
}

@Composable
private fun TrendingItemRow(context: Context, item: TrendingWidgetItem) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable(actionStartActivity(mainAppIntent(context))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Poster Thumbnail
        if (item.posterBitmap != null) {
            Image(
                provider = ImageProvider(item.posterBitmap),
                contentDescription = item.title,
                modifier = GlanceModifier
                    .width(48.dp)
                    .height(68.dp)
                    .cornerRadius(8.dp)
            )
        } else {
            Box(
                modifier = GlanceModifier
                    .width(48.dp)
                    .height(68.dp)
                    .cornerRadius(8.dp)
                    .background(ColorProvider(day = Color(0xFF222222), night = Color(0xFF222222))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.title.take(1).uppercase(Locale.getDefault()),
                    style = TextStyle(
                        color = ColorProvider(day = Color.White, night = Color.White),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Spacer(modifier = GlanceModifier.width(12.dp))

        // Title and Rating Column
        Column(
            modifier = GlanceModifier.defaultWeight()
        ) {
            Text(
                text = item.title,
                style = TextStyle(
                    color = ColorProvider(day = Color.White, night = Color.White),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 2
            )

            Spacer(modifier = GlanceModifier.height(4.dp))

            // Rating Display
            val formattedRating = if (item.rating > 0.0) {
                String.format(Locale.getDefault(), "★ %.1f", item.rating)
            } else {
                "★ N/A"
            }

            Text(
                text = formattedRating,
                style = TextStyle(
                    color = ColorProvider(day = Color(0xFFFFC107), night = Color(0xFFFFC107)),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

private fun mainAppIntent(context: Context) = Intent(context, MainActivity::class.java).apply {
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
}

private var widgetUpdateJob: kotlinx.coroutines.Job? = null
private val widgetUpdateScope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default)

suspend fun updateTrendingWidget(context: Context) {
    try {
        widgetUpdateJob?.cancel()
        widgetUpdateJob = widgetUpdateScope.launch {
            kotlinx.coroutines.delay(200L)
            TrendingWidget().updateAll(context)
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
