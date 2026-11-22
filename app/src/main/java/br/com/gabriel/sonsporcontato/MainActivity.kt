package br.com.gabriel.sonsporcontato

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import br.com.gabriel.sonsporcontato.core.Player
import br.com.gabriel.sonsporcontato.data.Repo
import br.com.gabriel.sonsporcontato.ui.AppRaiz
import br.com.gabriel.sonsporcontato.ui.Tema
import br.com.gabriel.sonsporcontato.ui.voltouAoApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(this)
        enableEdgeToEdge()
        setContent {
            Tema {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRaiz()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        voltouAoApp.intValue++
    }

    override fun onPause() {
        super.onPause()
        Player.pararPrevia()
    }
}
