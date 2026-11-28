package com.shalenmathew.movieflix.core.utils

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.ChipGroup
import com.shalenmathew.movieflix.R
import com.shalenmathew.movieflix.data.remote.MediaShareDataLoader
import com.shalenmathew.movieflix.domain.model.MediaShareData
import com.shalenmathew.movieflix.domain.model.MovieResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

class MediaSharePosterPicker(fragment: Fragment) {
    private var pendingResult: ((Uri?) -> Unit)? = null
    private val launcher = fragment.registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val result = pendingResult
        pendingResult = null
        result?.invoke(uri)
    }

    fun launch(onResult: (Uri?) -> Unit) {
        pendingResult = onResult
        launcher.launch("image/*")
    }
}

enum class MediaShareTemplate(
    val id: String,
    val title: String,
    @param:LayoutRes val layoutResId: Int
) {
    KEEP_IT_SIMPLE("keep_it_simple", "Keep It Simple", R.layout.layout_sharable_media_simple),
    FILM_STILL_POSTER("film_still", "Old Polaroid", R.layout.layout_sharable_media_film_still),
    RETRO_DROP("retro_drop", "Retro Drop", R.layout.layout_sharable_media_retro_drop),
    EDITORIAL_POSTER("editorial_poster", "Editorial Poster", R.layout.layout_sharable_media_editorial),
    CHARACTER_POSTER("editorial_poster_2", "Editorial Poster 2", R.layout.layout_sharable_media_character),
    SERIES_HEATMAP_POSTER("series_heatmap", "Series Heatmap", R.layout.layout_sharable_media_series_heatmap)
}

object MediaShareImageGenerator {

    fun generateImage(
        context: Context,
        movie: MovieResult,
        heroBitmap: Bitmap?,
        template: MediaShareTemplate,
        clientProvider: String? = null,
        directorName: String? = null,
        castName: String? = null,
        characterName: String? = null,
        seasonRatingsMap: Map<Int, List<Double?>>? = null,
        retroColorHex: String = "#28739E"
    ): Bitmap {
        val shareView = LayoutInflater.from(context).inflate(template.layoutResId, null)

        val title = movie.title ?: movie.name ?: ""
        val isTv = movie.mediaType.equals("tv", ignoreCase = true)

        if (template == MediaShareTemplate.KEEP_IT_SIMPLE) {
            shareView.findViewById<TextView>(R.id.simple_media_title)?.text = title

            val directorOrCast = directorName?.takeIf(String::isNotBlank)
                ?: castName?.takeIf(String::isNotBlank)
                ?: characterName?.takeIf(String::isNotBlank)
                ?: ""
            shareView.findViewById<TextView>(R.id.simple_media_director)?.text = directorOrCast.uppercase(Locale.ENGLISH)

            val heroImageView = shareView.findViewById<ImageView>(R.id.simple_media_hero_image)
            if (heroImageView != null && heroBitmap != null) {
                val roundedHero = getRoundedCornerBitmap(heroBitmap, 32f)
                heroImageView.setImageBitmap(roundedHero)
            }
        } else if (template == MediaShareTemplate.FILM_STILL_POSTER) {
            shareView.findViewById<TextView>(R.id.film_still_title)?.text = title

            val directorText = directorName?.takeIf(String::isNotBlank)?.uppercase(Locale.ENGLISH) ?: "UNKNOWN"
            shareView.findViewById<TextView>(R.id.film_still_directed_by)?.text =
                formatMetadataLine("directed by", directorText)

            val castText = castName?.takeIf(String::isNotBlank)?.uppercase(Locale.ENGLISH) ?: "UNKNOWN"
            shareView.findViewById<TextView>(R.id.film_still_starring)?.text =
                formatMetadataLine("starring", castText)

            val formattedDate = formatCompactDate(movie.releaseDate).uppercase(Locale.ENGLISH)
            shareView.findViewById<TextView>(R.id.film_still_released)?.text =
                formatMetadataLine("released", formattedDate)

            shareView.findViewById<TextView>(R.id.film_still_branding)?.text = "MOVIEFLIX"

            val imageView = shareView.findViewById<ImageView>(R.id.film_still_image)
            if (imageView != null && heroBitmap != null) {
                imageView.setImageBitmap(heroBitmap)
            }
        } else if (template == MediaShareTemplate.RETRO_DROP) {
            shareView.findViewById<View>(R.id.sharable_media_root)?.setBackgroundColor(Color.parseColor(retroColorHex))
            shareView.findViewById<TextView>(R.id.retro_drop_title)?.text = title

            val pillView = shareView.findViewById<TextView>(R.id.retro_drop_pill)
            if (pillView != null) {
                pillView.text = context.getString(R.string.app_name).lowercase(Locale.ENGLISH)
                val pillBg = ContextCompat.getDrawable(context, R.drawable.bg_retro_drop_pill)?.mutate()
                (pillBg as? android.graphics.drawable.GradientDrawable)?.apply {
                    setColor(Color.parseColor(retroColorHex))
                    setStroke(4, Color.parseColor("#FDEDC9"))
                }
                pillView.background = pillBg
            }

            val imageView = shareView.findViewById<ImageView>(R.id.retro_drop_image)
            if (imageView != null && heroBitmap != null) {
                val roundedHero = getRoundedCornerBitmap(heroBitmap, 48f)
                imageView.setImageBitmap(roundedHero)
            }
        } else if (template == MediaShareTemplate.SERIES_HEATMAP_POSTER) {
            shareView.findViewById<TextView>(R.id.heatmap_show_title)?.text = title
            shareView.findViewById<TextView>(R.id.heatmap_brand_title)?.text =
                "| " + context.getString(R.string.app_name).uppercase(Locale.ENGLISH)

            val imageView = shareView.findViewById<ImageView>(R.id.heatmap_hero_image)
            if (imageView != null && heroBitmap != null) {
                imageView.setImageBitmap(heroBitmap)
            }

            val rowsContainer = shareView.findViewById<LinearLayout>(R.id.heatmap_episodes_rows_container)
            val headersRow = shareView.findViewById<LinearLayout>(R.id.heatmap_season_headers_row)
            val avgRowContainer = shareView.findViewById<LinearLayout>(R.id.heatmap_avg_row_container)

            val seasonCount = seasonRatingsMap?.keys?.size?.coerceIn(1, 10) ?: 1
            val canvasWidth = if (seasonCount > 5) 1080 + ((seasonCount - 5) * 110) else 1080
            val contentWidth = canvasWidth - 120
            val posterColumnWidth = (contentWidth * 0.30f).toInt()
            val columnGap = 20
            val maxEpisodeCount = seasonRatingsMap?.values?.maxOfOrNull { it.size }?.coerceAtMost(30) ?: 30
            val labelWidth = if (maxEpisodeCount >= 10) 78 else 60
            val gridWidth = contentWidth - posterColumnWidth - columnGap
            val cellWidth = ((gridWidth - labelWidth) / seasonCount).coerceAtMost(106)
            val cellHeight = (cellWidth * 0.40f).toInt().coerceIn(32, 40)
            val cellTextSize = cellHeight * 0.60f
            val episodeLabelTextSize = (cellHeight * 0.72f).coerceAtMost(labelWidth * 0.48f)

            if (rowsContainer != null) {
                rowsContainer.removeAllViews()

                // Only show the actual seasons the show has (no fake dash columns for non-existent seasons)
                val availableSeasons = seasonRatingsMap?.keys?.sorted()?.take(10)?.takeIf { it.isNotEmpty() } ?: listOf(1)

                if (headersRow != null) {
                    headersRow.removeAllViews()
                    headersRow.gravity = Gravity.CENTER_HORIZONTAL
                    headersRow.addView(TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(labelWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
                    })
                    for (sNum in availableSeasons) {
                        headersRow.addView(TextView(context).apply {
                            layoutParams = LinearLayout.LayoutParams(cellWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
                            text = "S$sNum"
                            setTextColor(Color.parseColor("#AAAAAA"))
                            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, episodeLabelTextSize)
                            gravity = Gravity.CENTER
                            typeface = ResourcesCompat.getFont(context, R.font.montserrat_bold)
                        })
                    }
                }

                val maxEpCount = availableSeasons.maxOfOrNull { sNum ->
                    seasonRatingsMap?.get(sNum)?.size ?: 30
                }?.coerceAtMost(30) ?: 30

                for (epNum in 1..maxEpCount) {
                    val rowLayout = LinearLayout(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = 8
                        }
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL or Gravity.CENTER_HORIZONTAL
                    }

                    val labelTv = TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(labelWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
                        text = "E$epNum"
                        maxLines = 1
                        includeFontPadding = false
                        setTextColor(Color.parseColor("#AAAAAA"))
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, episodeLabelTextSize)
                        typeface = ResourcesCompat.getFont(context, R.font.montserrat_bold)
                    }
                    rowLayout.addView(labelTv)

                    for (sNum in availableSeasons) {
                        val ratingsList = seasonRatingsMap?.get(sNum)
                        val rating = if (ratingsList != null && epNum <= ratingsList.size) ratingsList[epNum - 1] else null

                        val scoreText = if (rating != null && rating > 0.0) {
                            String.format(Locale.ENGLISH, "%.1f", rating)
                        } else {
                            "-"
                        }

                        val scoreVal = scoreText.toDoubleOrNull()
                        val (textColor, bgDrawable) = when {
                            scoreText == "-" || scoreVal == null || scoreVal <= 0.0 ->
                                Color.WHITE to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_gray)
                            scoreVal >= 9.0 ->
                                Color.WHITE to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_dark_green)
                            scoreVal >= 8.0 ->
                                Color.BLACK to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_green)
                            scoreVal >= 7.6 ->
                                Color.BLACK to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_mint)
                            scoreVal >= 5.0 ->
                                Color.BLACK to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_yellow)
                            else ->
                                Color.WHITE to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_red)
                        }

                        val cellTv = TextView(context).apply {
                            layoutParams = LinearLayout.LayoutParams(cellWidth - 6, cellHeight).apply {
                                setMargins(3, 0, 3, 0)
                            }
                            gravity = Gravity.CENTER
                            text = scoreText
                            setTextColor(textColor)
                            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, cellTextSize)
                            includeFontPadding = false
                            maxLines = 1
                            typeface = ResourcesCompat.getFont(context, R.font.montserrat_bold)
                            background = bgDrawable
                        }
                        rowLayout.addView(cellTv)
                    }
                    rowsContainer.addView(rowLayout)
                }

                if (avgRowContainer != null) {
                    val labelView = avgRowContainer.getChildAt(0)
                    avgRowContainer.removeAllViews()
                    avgRowContainer.gravity = Gravity.CENTER_HORIZONTAL
                    if (labelView != null) {
                        labelView.layoutParams = LinearLayout.LayoutParams(labelWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
                        (labelView as? TextView)?.apply {
                            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, episodeLabelTextSize)
                            includeFontPadding = false
                            maxLines = 1
                        }
                        avgRowContainer.addView(labelView)
                    }

                    for (sNum in availableSeasons) {
                        val ratingsList = seasonRatingsMap?.get(sNum) ?: emptyList()
                        val validRatings = ratingsList.filter { it != null && it > 0.0 }.map { it!! }
                        val rawAvg = if (validRatings.isNotEmpty()) validRatings.average() else 0.0
                        val avgScore = if (rawAvg > 0.0) String.format(Locale.ENGLISH, "%.1f", rawAvg).toDouble() else 0.0
                        val avgText = if (avgScore > 0.0) String.format(Locale.ENGLISH, "%.1f", avgScore) else "-"

                        val scoreVal = avgScore.takeIf { it > 0.0 }
                        val (textColor, bgDrawable) = when {
                            scoreVal == null ->
                                Color.WHITE to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_gray)
                            scoreVal >= 9.0 ->
                                Color.WHITE to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_dark_green)
                            scoreVal >= 8.0 ->
                                Color.BLACK to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_green)
                            scoreVal >= 7.6 ->
                                Color.BLACK to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_mint)
                            scoreVal >= 5.0 ->
                                Color.BLACK to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_yellow)
                            else ->
                                Color.WHITE to ContextCompat.getDrawable(context, R.drawable.bg_heatmap_red)
                        }

                        val avgCellTv = TextView(context).apply {
                            layoutParams = LinearLayout.LayoutParams(cellWidth - 6, cellHeight).apply {
                                setMargins(3, 0, 3, 0)
                            }
                            gravity = Gravity.CENTER
                            text = avgText
                            setTextColor(textColor)
                            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, cellTextSize)
                            typeface = ResourcesCompat.getFont(context, R.font.montserrat_bold)
                            includeFontPadding = false
                            setPadding(0, 4, 0, 4)
                            background = bgDrawable
                        }
                        avgRowContainer.addView(avgCellTv)
                    }
                }
            }
        } else if (template == MediaShareTemplate.CHARACTER_POSTER) {
            shareView.findViewById<TextView>(R.id.character_client)?.text =
                clientProvider?.takeIf(String::isNotBlank)?.uppercase(Locale.ENGLISH) ?: "PARAMOUNT"
            shareView.findViewById<TextView>(R.id.character_category)?.text =
                if (isTv) "TV SERIES" else "FEATURE FILM"
            shareView.findViewById<TextView>(R.id.character_name)?.text =
                characterName?.takeIf(String::isNotBlank) ?: "LEAD CHARACTER"
            shareView.findViewById<TextView>(R.id.character_artist)?.text =
                castName?.takeIf(String::isNotBlank) ?: "FEATURED ARTIST"
            shareView.findViewById<TextView>(R.id.character_release_date)?.text =
                formatCompactDate(movie.releaseDate)
            shareView.findViewById<TextView>(R.id.character_title)?.text = title
            shareView.findViewById<TextView>(R.id.character_service_credit)?.text =
                directorName?.takeIf(String::isNotBlank) ?: "DIRECTOR NAME"
            shareView.findViewById<TextView>(R.id.character_overview)?.text =
                movie.overview?.takeIf(String::isNotBlank)
                    ?: "A story worth discovering. Add a description to learn more about this title."
            val imageView = shareView.findViewById<ImageView>(R.id.character_hero_image)
            if (imageView != null && heroBitmap != null) {
                imageView.setImageBitmap(heroBitmap)
            }
        } else {
            shareView.findViewById<TextView>(R.id.media_title)?.text = title

            val categoryText = if (isTv) "TV-SERIES" else "FEATURE FILM"
            shareView.findViewById<TextView>(R.id.media_category)?.text = categoryText
            shareView.findViewById<TextView>(R.id.media_subtitle)?.text =
                if (isTv) "TV SERIES" else "FEATURE FILM"

            val rawDate = movie.releaseDate ?: ""
            val formattedDate = formatDate(rawDate)
            shareView.findViewById<TextView>(R.id.media_release_date)?.text = formattedDate

            val clientText = clientProvider?.uppercase(Locale.ENGLISH) ?: "HBO"
            shareView.findViewById<TextView>(R.id.media_client)?.text = clientText
            shareView.findViewById<TextView>(R.id.media_app_branding)?.text = "MOVIEFLIX"

            val directorText = directorName ?: "Director"
            shareView.findViewById<TextView>(R.id.media_director_label)?.text = directorText

            val heroImageView = shareView.findViewById<ImageView>(R.id.media_hero_image)
            if (heroImageView != null && heroBitmap != null) {
                val roundedHero = getRoundedCornerBitmap(heroBitmap, 32f)
                heroImageView.setImageBitmap(roundedHero)
            }
        }

        val seasonCount = (seasonRatingsMap?.keys?.size ?: 1).coerceIn(1, 10)
        val width = if (template == MediaShareTemplate.SERIES_HEATMAP_POSTER) {
            if (seasonCount > 5) 1080 + ((seasonCount - 5) * 110) else 1080
        } else {
            1080
        }
        shareView.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        if (template == MediaShareTemplate.SERIES_HEATMAP_POSTER) {
            val gridHeight = shareView.findViewById<View>(R.id.heatmap_grid_container)?.measuredHeight
            val posterCard = shareView.findViewById<View>(R.id.heatmap_poster_card)
            val showTitle = shareView.findViewById<TextView>(R.id.heatmap_show_title)
            if (gridHeight != null && posterCard != null && showTitle != null) {
                val titleLayoutParams = showTitle.layoutParams as LinearLayout.LayoutParams
                val titleHeight = showTitle.measuredHeight + titleLayoutParams.topMargin
                val episodeCount = shareView.findViewById<LinearLayout>(
                    R.id.heatmap_episodes_rows_container
                )?.childCount ?: 0
                val cardHeight = (gridHeight - titleHeight).coerceAtLeast(0)
                posterCard.layoutParams = posterCard.layoutParams.apply {
                    height = cardHeight
                }
                shareView.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                )
            }
        }
        val bottomPadding = if (template == MediaShareTemplate.SERIES_HEATMAP_POSTER) {
            shareView.findViewById<View>(R.id.heatmap_episodes_rows_container)?.height?.let { it / 10 } ?: 0
        } else 0
        val measuredHeight = (shareView.measuredHeight + bottomPadding).coerceAtLeast(100)
        shareView.layout(0, 0, width, measuredHeight)
        val bitmap = Bitmap.createBitmap(width, measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        shareView.draw(canvas)

        return bitmap
    }

    private fun getRoundedCornerBitmap(bitmap: Bitmap, cornerRadiusPx: Float): Bitmap {
        val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.BLACK
        }
        val rect = android.graphics.Rect(0, 0, bitmap.width, bitmap.height)
        val rectF = android.graphics.RectF(rect)

        canvas.drawRoundRect(rectF, cornerRadiusPx, cornerRadiusPx, paint)
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(bitmap, rect, rect, paint)

        return output
    }

    private fun formatMetadataLine(label: String, value: String): CharSequence {
        val fullText = "$label $value"
        val spannable = android.text.SpannableString(fullText)
        val labelLength = label.length

        spannable.setSpan(
            android.text.style.ForegroundColorSpan(Color.parseColor("#666666")),
            0, labelLength,
            android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )

        spannable.setSpan(
            android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
            labelLength, fullText.length,
            android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        spannable.setSpan(
            android.text.style.ForegroundColorSpan(Color.BLACK),
            labelLength, fullText.length,
            android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )

        return spannable
    }

    private fun formatDate(rawDate: String?): String {
        if (rawDate.isNullOrBlank()) return "UNKNOWN"
        return try {
            val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
            val date = inputFormat.parse(rawDate)
            if (date != null) {
                val outputFormat = SimpleDateFormat("MMM yyyy", Locale.ENGLISH)
                outputFormat.format(date).uppercase(Locale.ENGLISH)
            } else {
                "UNKNOWN"
            }
        } catch (e: Exception) {
            "UNKNOWN"
        }
    }

    private fun formatCompactDate(rawDate: String?): String {
        if (rawDate.isNullOrBlank()) return "UNKNOWN"
        return try {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).parse(rawDate)
            if (date != null) {
                SimpleDateFormat("MMM yyyy", Locale.ENGLISH)
                    .format(date)
                    .uppercase(Locale.ENGLISH)
            } else {
                "UNKNOWN"
            }
        } catch (e: Exception) {
            "UNKNOWN"
        }
    }
}

fun shareMediaCard(
    fragment: Fragment,
    movie: MovieResult,
    posterPicker: MediaSharePosterPicker,
    mediaShareDataLoader: MediaShareDataLoader
) {
    val ctx = fragment.context ?: return

    showToast(ctx, "Generating sharable image...")

    fragment.lifecycleScope.launch {
        try {
            val shareData = mediaShareDataLoader.load(movie)

            val posterPath = movie.posterPath ?: movie.backdropPath
            val backdropPath = movie.backdropPath ?: movie.posterPath

            val (posterBitmap, backdropBitmap) = coroutineScope {
                val posterDef = async(Dispatchers.IO) {
                    val isLocal = posterPath != null && (posterPath.startsWith("content://") || posterPath.count { it == '/' } > 1)
                    val fullPath = if (isLocal) posterPath else "https://image.tmdb.org/t/p/original/".plus(posterPath ?: "")
                    try { Glide.with(fragment).asBitmap().load(fullPath).submit(1080, 1600).get() } catch (e: Exception) { null }
                }
                val backdropDef = async(Dispatchers.IO) {
                    val isLocal = backdropPath != null && (backdropPath.startsWith("content://") || backdropPath.count { it == '/' } > 1)
                    val fullPath = if (isLocal) backdropPath else "https://image.tmdb.org/t/p/original/".plus(backdropPath ?: "")
                    try { Glide.with(fragment).asBitmap().load(fullPath).submit(1280, 720).get() } catch (e: Exception) { null }
                }
                posterDef.await() to backdropDef.await()
            }

            showMediaSharePreviewBottomSheet(fragment, movie, posterBitmap, backdropBitmap, shareData, posterPicker)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            e.printStackTrace()
            showToast(ctx, "Failed to generate image")
        }
    }
}

private fun showMediaSharePreviewBottomSheet(
    fragment: Fragment,
    movie: MovieResult,
    posterBitmap: Bitmap?,
    backdropBitmap: Bitmap?,
    shareData: MediaShareData,
    posterPicker: MediaSharePosterPicker
) {
    val ctx = fragment.context ?: return
    val dialog = BottomSheetDialog(ctx, R.style.SheetDialog)
    dialog.setOnShowListener { dialogInterface ->
        val bottomSheetDialog = dialogInterface as BottomSheetDialog
        val bottomSheet = bottomSheetDialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        if (bottomSheet != null) {
            val behavior = BottomSheetBehavior.from(bottomSheet)
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
        }
    }

    val view = fragment.layoutInflater.inflate(R.layout.bottom_sheet_share_preview, null)
    val previewImg = view.findViewById<ImageView>(R.id.share_preview_image)
    val chipGroup = view.findViewById<ChipGroup>(R.id.share_template_chip_group)
    val downloadBtn = view.findViewById<View>(R.id.share_download_btn)
    val shareBtn = view.findViewById<View>(R.id.share_now_btn)
    val cancelBtn = view.findViewById<View>(R.id.share_cancel_btn)
    val customPosterBtn = view.findViewById<View>(R.id.share_custom_poster_btn)

    val isTv = movie.mediaType.equals("tv", ignoreCase = true)
    view.findViewById<View>(R.id.chip_template_classic).visibility = View.GONE
    view.findViewById<View>(R.id.chip_template_minimal).visibility = View.GONE
    view.findViewById<View>(R.id.chip_media_simple).visibility = View.VISIBLE
    view.findViewById<View>(R.id.chip_media_film_still).visibility = View.VISIBLE
    view.findViewById<View>(R.id.chip_media_retro_drop).visibility = View.VISIBLE
    view.findViewById<View>(R.id.chip_media_editorial).visibility = View.VISIBLE
    view.findViewById<View>(R.id.chip_media_character).visibility = View.VISIBLE
    view.findViewById<View>(R.id.chip_media_heatmap).visibility = if (isTv) View.VISIBLE else View.GONE
    customPosterBtn.visibility = View.VISIBLE
    val chipBackgroundColors = android.content.res.ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(
            ContextCompat.getColor(ctx, R.color.app_color),
            ContextCompat.getColor(ctx, R.color.dark_gray)
        )
    )
    chipGroup?.let { group ->
        for (index in 0 until group.childCount) {
            (group.getChildAt(index) as? com.google.android.material.chip.Chip)?.apply {
                chipBackgroundColor = chipBackgroundColors
                checkedIconTint = ContextCompat.getColorStateList(ctx, R.color.white)
                setTextColor(ContextCompat.getColorStateList(ctx, R.color.white))
            }
        }
    }
    var selectedTemplate = if (isTv && shareData.isHeatmapAllowed) {
        MediaShareTemplate.SERIES_HEATMAP_POSTER
    } else {
        MediaShareTemplate.KEEP_IT_SIMPLE
    }
    chipGroup?.check(
        if (selectedTemplate == MediaShareTemplate.SERIES_HEATMAP_POSTER) {
            R.id.chip_media_heatmap
        } else {
            R.id.chip_media_simple
        }
    )
    var isCustomImage = false
    var customBitmap: Bitmap? = null

    fun currentHeroBitmap(): Bitmap? {
        if (isCustomImage) return customBitmap
        return if (selectedTemplate == MediaShareTemplate.FILM_STILL_POSTER || selectedTemplate == MediaShareTemplate.RETRO_DROP) {
            backdropBitmap ?: posterBitmap
        } else {
            posterBitmap ?: backdropBitmap
        }
    }

    var currentBitmap = MediaShareImageGenerator.generateImage(
        ctx, movie, currentHeroBitmap(), selectedTemplate,
        shareData.clientProvider, shareData.directorName, shareData.castName,
        shareData.characterName, shareData.seasonRatingsMap
    )

    val colorPaletteContainer = view.findViewById<View>(R.id.share_color_palette_container)
    val swatchBlueFrame = view.findViewById<View>(R.id.color_swatch_blue_frame)
    val swatchGreenFrame = view.findViewById<View>(R.id.color_swatch_green_frame)
    val swatchRedFrame = view.findViewById<View>(R.id.color_swatch_red_frame)

    var selectedRetroColor = "#28739E"

    fun updateColorPaletteVisibility() {
        if (selectedTemplate == MediaShareTemplate.RETRO_DROP) {
            colorPaletteContainer?.visibility = View.VISIBLE
        } else {
            colorPaletteContainer?.visibility = View.GONE
        }
    }

    fun updatePreview() {
        updateColorPaletteVisibility()
        currentBitmap = MediaShareImageGenerator.generateImage(
            ctx, movie, currentHeroBitmap(), selectedTemplate,
            shareData.clientProvider, shareData.directorName, shareData.castName,
            shareData.characterName, shareData.seasonRatingsMap,
            selectedRetroColor
        )
        previewImg.setImageBitmap(currentBitmap)
    }

    fun selectRetroColor(colorHex: String) {
        selectedRetroColor = colorHex
        swatchBlueFrame?.setBackgroundResource(if (colorHex == "#28739E") R.drawable.bg_color_swatch_selected else android.R.color.transparent)
        swatchGreenFrame?.setBackgroundResource(if (colorHex == "#2dac77") R.drawable.bg_color_swatch_selected else android.R.color.transparent)
        swatchRedFrame?.setBackgroundResource(if (colorHex == "#ac2d2d") R.drawable.bg_color_swatch_selected else android.R.color.transparent)
        updatePreview()
    }

    swatchBlueFrame?.setOnClickListener { selectRetroColor("#28739E") }
    swatchGreenFrame?.setOnClickListener { selectRetroColor("#2dac77") }
    swatchRedFrame?.setOnClickListener { selectRetroColor("#ac2d2d") }

    previewImg.setImageBitmap(currentBitmap)

    chipGroup?.setOnCheckedStateChangeListener { _, checkedIds ->
        if (R.id.chip_media_heatmap in checkedIds) {
            if (!shareData.isHeatmapAllowed) {
                showToast(ctx, "Series Heatmap poster supports up to 10 seasons and 30 episodes per season")
                chipGroup.check(R.id.chip_media_simple)
                return@setOnCheckedStateChangeListener
            }
        }
        selectedTemplate = when {
            R.id.chip_media_simple in checkedIds -> MediaShareTemplate.KEEP_IT_SIMPLE
            R.id.chip_media_film_still in checkedIds -> MediaShareTemplate.FILM_STILL_POSTER
            R.id.chip_media_retro_drop in checkedIds -> MediaShareTemplate.RETRO_DROP
            R.id.chip_media_character in checkedIds -> MediaShareTemplate.CHARACTER_POSTER
            R.id.chip_media_heatmap in checkedIds -> MediaShareTemplate.SERIES_HEATMAP_POSTER
            else -> MediaShareTemplate.EDITORIAL_POSTER
        }
        updatePreview()
    }

    customPosterBtn.setOnClickListener {
        posterPicker.launch { uri ->
            if (uri != null) {
                fragment.lifecycleScope.launch(Dispatchers.IO) {
                    val customPoster = try {
                        Glide.with(fragment)
                            .asBitmap()
                            .load(uri)
                            .fitCenter()
                            .submit(1080, 1600)
                            .get()
                    } catch (e: Exception) {
                        null
                    }

                    withContext(Dispatchers.Main) {
                        if (!dialog.isShowing) return@withContext
                        if (customPoster == null) {
                            showToast(ctx, "Unable to load selected poster")
                        } else {
                            isCustomImage = true
                            customBitmap = customPoster
                            updatePreview()
                        }
                    }
                }
            }
        }
    }

    downloadBtn.setOnClickListener {
        saveMediaBitmapToGallery(ctx, currentBitmap)
        dialog.dismiss()
    }

    shareBtn.setOnClickListener {
        saveAndShareMediaBitmap(fragment, currentBitmap)
        dialog.dismiss()
    }

    cancelBtn.setOnClickListener {
        dialog.dismiss()
    }

    dialog.setContentView(view)
    dialog.show()
}

private fun saveMediaBitmapToGallery(context: Context, bitmap: Bitmap) {
    val filename = "MovieFlix_Share_${System.currentTimeMillis()}.png"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MovieFlix")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }

    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)

    try {
        uri?.let {
            val stream = resolver.openOutputStream(it)
            if (stream != null) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                stream.close()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(it, values, null, null)
                }
                showToast(context, "Saved to Gallery!")
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
        showToast(context, "Failed to save image")
    }
}

private fun saveAndShareMediaBitmap(fragment: Fragment, bitmap: Bitmap) {
    val context = fragment.context ?: return
    try {
        val cachePath = File(context.cacheDir, "shared_images")
        cachePath.mkdirs()
        val file = File(cachePath, "movie_share.png")
        val stream = FileOutputStream(file)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        stream.close()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        fragment.startActivity(Intent.createChooser(intent, "Share Movie"))
    } catch (e: Exception) {
        e.printStackTrace()
        showToast(context, "Failed to share image")
    }
}
