package com.example.passi

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.navigation.ui.setupWithNavController
import com.example.passi.core.service.ForegroundService
import com.example.passi.core.utility.Utility
import com.example.passi.databinding.ActivityMainBinding
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val sharedViewModel: SharedViewModel by viewModels()

    private val requestPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            if (results[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
                sharedViewModel.setMeteo(true)
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                results[Manifest.permission.ACTIVITY_RECOGNITION] == true
            ) {
                avviaServizioSeAbilitato()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // il tema e' NoActionBar: la barra superiore ora e' la MaterialToolbar del
        // layout, e va registrata qui perche' setupActionBarWithNavController()
        // possa continuare a scriverci il titolo della destinazione corrente
        setSupportActionBar(binding.toolbar)

        richiediPermessiMancanti()
        avviaServizioSeAbilitato()

        val navView: BottomNavigationView = binding.navView
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment_activity_main) as NavHostFragment
        val navController = navHostFragment.navController
        val appBarConfiguration = AppBarConfiguration(
            setOf(
                R.id.navigation_home,
                R.id.navigation_goals,
                R.id.navigation_stats,
                R.id.navigation_settings
            )
        )
        setupActionBarWithNavController(navController, appBarConfiguration)
        navView.setupWithNavController(navController)
    }

    private fun richiediPermessiMancanti() {
        val permissions = buildList {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val permissionsToRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (permissionsToRequest.isNotEmpty()) {
            requestPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    private fun avviaServizioSeAbilitato() {
        val ut = Utility()
        if (ut.loadBoolean(this, ForegroundService.KEY_RACCOLTA_ATTIVA) &&
            ut.hasActivityRecognitionPermission(this) &&
            !ForegroundService.isRunning.value
        ) {
            ContextCompat.startForegroundService(
                this,
                Intent(this, ForegroundService::class.java)
            )
        }
    }
}
