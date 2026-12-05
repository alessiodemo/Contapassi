package com.example.passi.stats

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.example.passi.R
import com.example.passi.core.data.AppDatabase
import com.example.passi.core.data.StepRepository
import com.example.passi.core.data.ut
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

class StatsFragment : Fragment() {



    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_stats, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val repository  = StepRepository(AppDatabase.getInstance(requireContext()).stepDao())


        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            view.findViewById<TextView>(R.id.mediaKmSettimana).text =
                getString(R.string.formato_km,
                    ut.formatTreCifre(repository.kmSettimana()))
            view.findViewById<TextView>(R.id.mediaKmMese).text =
                getString(R.string.formato_km, ut.formatTreCifre(repository.kmMese()))
            view.findViewById<TextView>(R.id.obiettiviRaggiunti).text =
                repository.goalsReached().toString()

            val rigaOggi = repository.getRow(repository.formatKey(ut.getDataOggi()))
            val goalEffettivo = if (rigaOggi.goal > 0) rigaOggi.goal else StepRepository.default_goal
            val goalFormattato = NumberFormat.getIntegerInstance(Locale.getDefault()).format(goalEffettivo)
            view.findViewById<TextView>(R.id.graficoObiettivo).text =
                getString(R.string.grafico_obiettivo, goalFormattato)

            val days = repository.getWeekSteps()
            view.findViewById<HistogramView>(R.id.histogramView).setData(days, goalEffettivo)
        }
    }

}