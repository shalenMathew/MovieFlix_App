package com.shalenmathew.movieflix.presentation.library

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.content.ContentValues
import android.provider.MediaStore
import android.os.Environment
import android.graphics.Bitmap.CompressFormat
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.databinding.DataBindingUtil
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.Gson
import com.shalenmathew.movieflix.R
import com.shalenmathew.movieflix.core.adapters.HorizontalAdapter
import com.shalenmathew.movieflix.presentation.MainActivity
import com.shalenmathew.movieflix.core.utils.QuickActionOverlay
import com.shalenmathew.movieflix.core.utils.ClickHandler
import com.shalenmathew.movieflix.core.utils.Constants
import com.shalenmathew.movieflix.core.utils.ListShareImageGenerator
import com.shalenmathew.movieflix.core.utils.ListShareTemplate
import com.shalenmathew.movieflix.core.utils.shareMediaCard
import com.shalenmathew.movieflix.core.utils.MediaSharePosterPicker
import com.shalenmathew.movieflix.data.remote.MediaShareDataLoader
import com.shalenmathew.movieflix.core.utils.showToast
import com.shalenmathew.movieflix.core.utils.shareMovie
import com.shalenmathew.movieflix.databinding.FragmentListDetailsBinding
import com.shalenmathew.movieflix.domain.model.MovieResult
import com.shalenmathew.movieflix.domain.model.UserCustomList
import com.shalenmathew.movieflix.presentation.viewmodels.CustomListViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

@AndroidEntryPoint
class ListDetailsFragment : Fragment() {
    @Inject lateinit var mediaShareDataLoader: MediaShareDataLoader
    private val mediaSharePosterPicker = MediaSharePosterPicker(this)

    private val viewModel: CustomListViewModel by viewModels()
    private var _binding: FragmentListDetailsBinding? = null
    private val mBinding get() = _binding!!

    private var listId: Int = -1
    private var listName: String = ""
    private var listDesc: String? = null
    private var currentList: UserCustomList? = null

    private lateinit var adapter: HorizontalAdapter
    private var currentMovies: List<MovieResult> = emptyList()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = DataBindingUtil.inflate<FragmentListDetailsBinding>(inflater, R.layout.fragment_list_details, container, false)
        return mBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        listId = arguments?.getInt("listId") ?: -1
        listName = arguments?.getString("listName") ?: ""
        listDesc = arguments?.getString("listDesc")

        setupUI()
        setupRecyclerView()
        observeData()
    }

    private fun setupUI() {
        mBinding.listDetailsName.text = listName
        mBinding.listDetailsDesc.text = listDesc ?: ""
        mBinding.listDetailsDesc.visibility = if (listDesc.isNullOrEmpty()) View.GONE else View.VISIBLE
        
        mBinding.listDetailsBackBtn.setOnClickListener {
            findNavController().popBackStack()
        }

        mBinding.listDetailsShareBtn.setOnClickListener {
            shareListAsImage()
        }
    }

    private fun setupRecyclerView() {
        adapter = HorizontalAdapter(
            onPosterClick = { movie ->
                if (ClickHandler.isClickAllowed() && findNavController().currentDestination?.id == R.id.listDetailsFragment) {
                    val bundle = Bundle()
                    bundle.putString(Constants.MEDIA_SEND_REQUEST_KEY, Gson().toJson(movie))
                    findNavController().navigate(R.id.movieDetailsFragment, bundle)
                }
            },
            onLongClick = { view, movie ->
                showFloatingQuickActions(view, movie)
            }
        )
        mBinding.listMoviesRv.adapter = adapter
    }

    private fun showFloatingQuickActions(targetView: View, movie: MovieResult) {
        val mainActivity = requireActivity() as? MainActivity ?: return
        
        val actions = mutableListOf<QuickActionOverlay.ActionItem>()

        actions.add(QuickActionOverlay.ActionItem(
            icon = R.drawable.baseline_share_24,
            label = getString(R.string.share).plus(" Movie"),
            action = { shareMediaCard(this, movie, mediaSharePosterPicker, mediaShareDataLoader) }
        ))

        actions.add(QuickActionOverlay.ActionItem(
            icon = R.drawable.baseline_add_circle_24,
            label = getString(R.string.add_to_list),
            action = { showChooseCustomListBottomSheet(movie) }
        ))

        mainActivity.showQuickActionMenu(
            targetView = targetView,
            actions = actions
        )
    }



    private fun showChooseCustomListBottomSheet(movie: MovieResult) {
        val ctx = context ?: return
        val dialog = BottomSheetDialog(ctx, R.style.SheetDialog)
        val view = layoutInflater.inflate(R.layout.bottom_sheet_choose_custom_list, null)
        
        val rv = view.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.choose_list_rv)
        val createBtn = view.findViewById<View>(R.id.create_new_list_btn)

        viewModel.allLists.observe(viewLifecycleOwner) { lists ->
            viewLifecycleOwner.lifecycleScope.launch {
                val checkList = mutableListOf<Int>()
                for (list in lists) {
                    if (viewModel.isMovieInList(list.id, movie.id ?: -1)) {
                        checkList.add(list.id)
                    }
                }
                
                val adapter = com.shalenmathew.movieflix.core.adapters.ChooseCustomListAdapter(
                    onListClick = { selectedList ->
                        viewLifecycleOwner.lifecycleScope.launch {
                            if (viewModel.isMovieInList(selectedList.id, movie.id ?: -1)) {
                                viewModel.removeMovieFromList(selectedList.id, movie.id ?: -1)
                                showToast(ctx, "Removed from ${selectedList.name}")
                            } else {
                                viewModel.addMovieToList(selectedList.id, movie)
                                showToast(ctx, "Added to ${selectedList.name}")
                            }
                        }
                    },
                    checkList = checkList
                )
                rv.adapter = adapter
                adapter.submitList(lists)
            }
        }

        createBtn.setOnClickListener {
            dialog.dismiss()
            showToast(ctx, "Go to Lists tab to create new lists")
        }

        dialog.setContentView(view)
        dialog.show()
    }

    private fun observeData() {
        viewModel.allLists.observe(viewLifecycleOwner) { lists ->
            val found = lists.find { it.id == listId }
            if (found != null) {
                currentList = found
                listName = found.name
                listDesc = found.description
                mBinding.listDetailsName.text = listName
                mBinding.listDetailsDesc.text = listDesc ?: ""
                mBinding.listDetailsDesc.visibility = if (listDesc.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
        }

        if (listId != -1) {
            viewModel.getMoviesInList(listId).observe(viewLifecycleOwner) { movies ->
                val movieResults = movies.map { 
                    MovieResult(
                        id = it.mediaId,
                        name = it.name,
                        title = it.name,
                        posterPath = it.posterPath,
                        backdropPath = it.backdropPath,
                        overview = it.overview,
                        mediaType = it.mediaType,
                        voteAverage = it.voteAverage,
                        releaseDate = it.releaseDate,
                        originalLanguage = it.originalLanguage
                    )
                }
                currentMovies = movieResults
                adapter.submitList(movieResults)
            }
        }
    }

    private fun shareListAsImage() {
        val moviesToShare = currentMovies.take(12)
        if (moviesToShare.isEmpty()) {
            showToast(requireContext(), "Add movies to the list first!")
            return
        }

        showToast(requireContext(), "Generating sharable image...")

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val posterBitmaps = moviesToShare.map { movie ->
                    val path = movie.posterPath
                    val isLocal = path != null && (path.startsWith("content://") || path.count { it == '/' } > 1)
                    val fullPath = if (isLocal) path else Constants.TMDB_POSTER_IMAGE_BASE_URL_W342.plus(path)
                    
                    Glide.with(this@ListDetailsFragment)
                        .asBitmap()
                        .load(fullPath)
                        .submit()
                        .get()
                }

                withContext(Dispatchers.Main) {
                    showSharePreviewBottomSheet(posterBitmaps)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    showToast(requireContext(), "Failed to generate image")
                }
            }
        }
    }

    private fun showSharePreviewBottomSheet(posterBitmaps: List<Bitmap>) {
        val dialog = BottomSheetDialog(requireContext(), R.style.SheetDialog)
        dialog.setOnShowListener { dialogInterface ->
            val bottomSheetDialog = dialogInterface as BottomSheetDialog
            val bottomSheet = bottomSheetDialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            if (bottomSheet != null) {
                val behavior = BottomSheetBehavior.from(bottomSheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        }
        val view = layoutInflater.inflate(R.layout.bottom_sheet_share_preview, null)

        val previewImg = view.findViewById<ImageView>(R.id.share_preview_image)
        val chipGroup = view.findViewById<ChipGroup>(R.id.share_template_chip_group)
        val downloadBtn = view.findViewById<View>(R.id.share_download_btn)
        val shareBtn = view.findViewById<View>(R.id.share_now_btn)
        val cancelBtn = view.findViewById<View>(R.id.share_cancel_btn)
        val chipBackgroundColors = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.app_color),
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.dark_gray)
            )
        )
        chipGroup?.let { group ->
            for (index in 0 until group.childCount) {
                (group.getChildAt(index) as? com.google.android.material.chip.Chip)?.apply {
                    chipBackgroundColor = chipBackgroundColors
                    checkedIconTint = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.white)
                    setTextColor(androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.white))
                }
            }
        }

        var selectedTemplate = ListShareTemplate.CLASSIC_DARK
        var currentBitmap = ListShareImageGenerator.generateImage(
            requireContext(),
            listName,
            listDesc,
            posterBitmaps,
            selectedTemplate
        )

        previewImg.setImageBitmap(currentBitmap)

        chipGroup?.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                selectedTemplate = when (checkedIds.first()) {
                    R.id.chip_template_minimal -> ListShareTemplate.MINIMAL_LIGHT
                    else -> ListShareTemplate.CLASSIC_DARK
                }
                currentBitmap = ListShareImageGenerator.generateImage(
                    requireContext(),
                    listName,
                    listDesc,
                    posterBitmaps,
                    selectedTemplate
                )
                previewImg.setImageBitmap(currentBitmap)
            }
        }

        downloadBtn.setOnClickListener {
            saveBitmapToGallery(currentBitmap)
            dialog.dismiss()
        }

        shareBtn.setOnClickListener {
            saveAndShareBitmap(currentBitmap)
            dialog.dismiss()
        }

        cancelBtn.setOnClickListener {
            dialog.dismiss()
        }

        dialog.setContentView(view)
        dialog.show()
    }

    private fun saveBitmapToGallery(bitmap: Bitmap) {
        val filename = "MovieFlix_List_${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MovieFlix")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val resolver = requireContext().contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)

        try {
            uri?.let {
                val stream = resolver.openOutputStream(it)
                if (stream != null) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    stream.close()
                    
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(it, values, null, null)
                    }
                    showToast(requireContext(), "Saved to Gallery!")
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            showToast(requireContext(), "Failed to save image")
        }
    }

    private fun saveAndShareBitmap(bitmap: Bitmap) {
        try {
            val cachePath = File(requireContext().cacheDir, "shared_images")
            cachePath.mkdirs()
            val file = File(cachePath, "movie_list_share.png")
            val stream = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.close()

            val uri = FileProvider.getUriForFile(requireContext(), "${requireContext().packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share List"))
        } catch (e: Exception) {
            e.printStackTrace()
            showToast(requireContext(), "Failed to share image")
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
