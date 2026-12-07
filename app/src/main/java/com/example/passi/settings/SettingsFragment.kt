package com.example.passi.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.passi.R
import com.example.passi.SharedViewModel
import com.example.passi.core.data.AppDatabase
import com.example.passi.core.data.StepRepository
import com.example.passi.core.service.ForegroundService
import com.example.passi.core.utility.Utility
import com.example.passi.core.widget.StepsWidget
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.launch

class SettingsFragment : Fragment(), SensorEventListener {

    private enum class AzionePermessoAttivita {
        NESSUNA,
        AVVIA_SERVIZIO,
        AVVIA_CALIBRAZIONE
    }

    // activityViewModels, non viewModels: con viewModels ogni Fragment ottiene la PROPRIA
    // istanza, quindi il setData() fatto qui non arrivava mai a HomeFragment.
    val model: SharedViewModel by activityViewModels()
    val ut = Utility()

    private var sensorManager: SensorManager? = null
    private var passiIniziali = -1
    private var passiContati = 0
    private var inCalibrazione = false
    private var azioneInAttesa = AzionePermessoAttivita.NESSUNA

    private val requestActivityPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
            val azione = azioneInAttesa
            azioneInAttesa = AzionePermessoAttivita.NESSUNA

            if (!ut.hasActivityRecognitionPermission(requireContext())) {
                Toast.makeText(
                    requireContext(),
                    R.string.permesso_attivita_necessario,
                    Toast.LENGTH_LONG
                ).show()
                return@registerForActivityResult
            }

            when (azione) {
                AzionePermessoAttivita.AVVIA_SERVIZIO -> avviaServizioContapassi()
                AzionePermessoAttivita.AVVIA_CALIBRAZIONE -> avviaCalibrazioneUI()
                AzionePermessoAttivita.NESSUNA -> Unit
            }
        }

    companion object {
        fun newInstance() = SettingsFragment()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sensorManager = requireContext().getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val repository = StepRepository(AppDatabase.getInstance(requireContext()).stepDao())

        val bottoneAvvia = view.findViewById<Button>(R.id.avviaCalibrazione)
        bottoneAvvia.setOnClickListener {
            if (inCalibrazione) {
                fermaCalibrazione()
                bottoneAvvia.setText(R.string.calibrazione_avvia)
            } else if (ut.hasActivityRecognitionPermission(requireContext())) {
                avviaCalibrazioneUI()
            } else {
                azioneInAttesa = AzionePermessoAttivita.AVVIA_CALIBRAZIONE
                richiediPermessiServizio(includiNotifiche = false)
            }
        }

        // crea l'observer che aggiorna l'interfaccia
        val obs = Observer<Boolean> { _ ->
            viewLifecycleOwner.lifecycleScope.launch {
                val key = repository.formatKey(ut.getDataOggi())
                val riga = repository.getRow(key)
                val calibrato = ut.loadData(requireContext(), "lunghezzaPasso")
                val passo = ut.lunghezzaPassoCm(requireContext(), riga.height)
                view.findViewById<TextView>(R.id.passoAttuale).text = getString(
                    if (calibrato > 0) R.string.passo_calibrato else R.string.passo_stimato,
                    ut.formatTreCifre(passo)
                )
                view.findViewById<EditText>(R.id.inputObiettivo).setText(riga.goal.toString())
                view.findViewById<EditText>(R.id.inputAltezza).setText(riga.height.toString())
                view.findViewById<EditText>(R.id.inputPeso).setText(riga.weight.toString())
            }
        }

        model.getData().observe(viewLifecycleOwner, obs)
        model.setData(true)

        view.findViewById<Button>(R.id.aggiornaValori).setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val altezza = view.findViewById<EditText>(R.id.inputAltezza).text.toString().toIntOrNull()
                val peso = view.findViewById<EditText>(R.id.inputPeso).text.toString().toIntOrNull()
                val obiettivo = view.findViewById<EditText>(R.id.inputObiettivo).text.toString().toIntOrNull()

                if ((altezza == null) || (peso == null) || (obiettivo == null) ||
                    (altezza <= 0) || (peso <= 0) || (obiettivo <= 0)
                ) {
                    Toast.makeText(
                        requireContext(),
                        R.string.valori_non_validi,
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                val key = repository.formatKey(ut.getDataOggi())
                repository.updateHeight(key, altezza)
                repository.updateGoal(key, obiettivo)
                repository.updateWeight(key, peso)

                StepsWidget.aggiornaTuttiIWidget(requireContext())

                model.setData(true)
                Toast.makeText(
                    requireContext(),
                    R.string.modifiche_salvate,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        val raccoltaSwitch = view.findViewById<MaterialSwitch>(R.id.raccolta_dati_switch)
        var updatingSwitchProgrammatically = false

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                ForegroundService.isRunning.collect { running ->
                    if (raccoltaSwitch.isChecked != running) {
                        updatingSwitchProgrammatically = true
                        raccoltaSwitch.isChecked = running
                        updatingSwitchProgrammatically = false
                    }
                }
            }
        }

        raccoltaSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (updatingSwitchProgrammatically) return@setOnCheckedChangeListener

            if (isChecked) {
                if (ut.hasActivityRecognitionPermission(requireContext())) {
                    avviaServizioContapassi()
                } else {
                    updatingSwitchProgrammatically = true
                    raccoltaSwitch.isChecked = false
                    updatingSwitchProgrammatically = false

                    azioneInAttesa = AzionePermessoAttivita.AVVIA_SERVIZIO
                    richiediPermessiServizio(includiNotifiche = true)
                }
            } else {
                ut.saveBoolean(requireContext(), ForegroundService.KEY_RACCOLTA_ATTIVA, false)
                requireContext().stopService(Intent(requireContext(), ForegroundService::class.java))
            }
        }

        view.findViewById<Button>(R.id.salvaCalibrazione).setOnClickListener {
            if (inCalibrazione) {
                fermaCalibrazione()
                bottoneAvvia.setText(R.string.calibrazione_avvia)
            }

            val testo = view.findViewById<EditText>(R.id.inputMetri).text.toString().replace(',', '.')
            val metri = testo.toDoubleOrNull()

            if (metri == null || metri < 20 || passiContati < 20) {
                Toast.makeText(
                    requireContext(),
                    R.string.calibrazione_troppo_corta,
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            val passoCm = metri * 100 / passiContati

            if (passoCm !in 30.0..110.0) {
                Toast.makeText(
                    requireContext(),
                    R.string.calibrazione_fuori_range,
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            ut.saveData(requireContext(), "lunghezzaPasso", passoCm.toFloat())
            model.setData(true)
            Toast.makeText(
                requireContext(),
                getString(R.string.calibrazione_salvata, ut.formatTreCifre(passoCm)),
                Toast.LENGTH_LONG
            ).show()
        }

        view.findViewById<Button>(R.id.azzeraCalibrazione).setOnClickListener {
            ut.saveData(requireContext(), "lunghezzaPasso", 0f)
            model.setData(true)
        }
    }

    private fun richiediPermessiServizio(includiNotifiche: Boolean) {
        val permissions = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
            if (includiNotifiche && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (permissions.isNotEmpty()) {
            requestActivityPermissionLauncher.launch(permissions.toTypedArray())
        }
    }

    private fun avviaServizioContapassi() {
        ut.saveBoolean(requireContext(), ForegroundService.KEY_RACCOLTA_ATTIVA, true)
        ContextCompat.startForegroundService(
            requireContext(),
            Intent(requireContext(), ForegroundService::class.java)
        )
    }

    private fun avviaCalibrazioneUI() {
        if (avviaCalibrazione()) {
            view?.findViewById<Button>(R.id.avviaCalibrazione)?.setText(R.string.calibrazione_ferma)
        } else {
            Toast.makeText(requireContext(), R.string.nessun_sensore, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val conteggio = event?.values?.get(0)?.toInt() ?: return
        if (passiIniziali < 0) passiIniziali = conteggio
        passiContati = conteggio - passiIniziali
        view?.findViewById<TextView>(R.id.passiCalibrazione)?.text = passiContati.toString()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun avviaCalibrazione(): Boolean {
        val sensore = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return false
        passiIniziali = -1
        passiContati = 0
        sensorManager?.registerListener(this, sensore, SensorManager.SENSOR_DELAY_UI)
        inCalibrazione = true
        return true
    }

    private fun fermaCalibrazione() {
        sensorManager?.unregisterListener(this)
        inCalibrazione = false
    }

    override fun onDestroyView() {
        super.onDestroyView()
        fermaCalibrazione()
    }
}
