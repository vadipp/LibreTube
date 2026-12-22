package com.github.libretube.ui.activities

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.github.libretube.R
import com.github.libretube.constants.PreferenceKeys
import com.github.libretube.databinding.ActivityWelcomeBinding
import com.github.libretube.helpers.PreferenceHelper
import com.github.libretube.ui.base.BaseActivity
import com.github.libretube.ui.dialogs.LoginDialog
import com.github.libretube.ui.models.WelcomeViewModel
import com.github.libretube.ui.preferences.BackupRestoreSettings

class WelcomeActivity : BaseActivity() {
    private val viewModel by viewModels<WelcomeViewModel> { WelcomeViewModel.Factory }
    private val restoreFilePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.restoreAdvancedBackup(this, uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityWelcomeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.backendSettings.setOnClickListener { LoginDialog().show(supportFragmentManager, null) }
        binding.restore.setOnClickListener { restoreFilePicker.launch(BackupRestoreSettings.JSON) }
        binding.okay.setOnClickListener {
            PreferenceHelper.putBoolean(PreferenceKeys.WELCOME_ACTIVITY_FINISHED, true)
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
        // Offline downloads remain accessible even before a backend is configured.
        binding.okay.isEnabled = true
    }

    override fun requestOrientationChange() {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
    }
}
