package id.pengawas.sekolah

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import id.pengawas.sekolah.data.Repository
import id.pengawas.sekolah.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = Repository(this)
        setContent { App(repository) }
    }
}
