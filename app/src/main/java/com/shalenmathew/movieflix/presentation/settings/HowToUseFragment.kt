package com.shalenmathew.movieflix.presentation.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.shalenmathew.movieflix.R
import com.shalenmathew.movieflix.core.adapters.FAQAdapter
import com.shalenmathew.movieflix.databinding.FragmentHowToUseBinding
import com.shalenmathew.movieflix.domain.model.FAQItem
import com.shalenmathew.movieflix.domain.model.FAQRow
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class HowToUseFragment : Fragment() {

    private var _binding: FragmentHowToUseBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHowToUseBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupRecyclerView()
    }

    private fun setupToolbar() {
        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }
    }

    private fun setupRecyclerView() {
        val faqRows = listOf(
            // --- Widget Setup & Issues ---
            FAQRow.Header(getString(R.string.faq_header_widget)),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_add_widget),
                    getString(R.string.faq_a_add_widget)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_battery_opt),
                    getString(R.string.faq_a_battery_opt)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_widget_sync),
                    getString(R.string.faq_a_widget_sync)
                )
            ),

            // --- Notifications ---
            FAQRow.Header(getString(R.string.faq_header_notifications)),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_notification_not_shown),
                    getString(R.string.faq_a_notification_not_shown)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_schedule_reminders),
                    getString(R.string.faq_a_schedule_reminders)
                )
            ),

            // --- Library & Media Management ---
            FAQRow.Header(getString(R.string.faq_header_library)),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_what_is_watchlist),
                    getString(R.string.faq_a_what_is_watchlist)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_what_is_favorites),
                    getString(R.string.faq_a_what_is_favorites)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_what_are_lists),
                    getString(R.string.faq_a_what_are_lists)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_what_are_collections),
                    getString(R.string.faq_a_what_are_collections)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_pinning_lists),
                    getString(R.string.faq_a_pinning_lists)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_hold_poster),
                    getString(R.string.faq_a_hold_poster)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_change_posters),
                    getString(R.string.faq_a_change_posters)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_media_gallery),
                    getString(R.string.faq_a_media_gallery)
                )
            ),

            // --- Series Tracking ---
            FAQRow.Header(getString(R.string.faq_header_series)),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_tracking_feature),
                    getString(R.string.faq_a_tracking_feature)
                )
            ),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_customize_tracking_banners),
                    getString(R.string.faq_a_customize_tracking_banners)
                )
            ),

            // --- Backup & Data ---
            FAQRow.Header(getString(R.string.faq_header_backup)),
            FAQRow.Item(
                FAQItem(
                    getString(R.string.faq_q_backup_data),
                    getString(R.string.faq_a_backup_data)
                )
            )
        )

        val adapter = FAQAdapter(faqRows)
        binding.rvFaq.adapter = adapter
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
