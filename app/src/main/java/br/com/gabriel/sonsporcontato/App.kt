package br.com.gabriel.sonsporcontato

import android.app.Application
import br.com.gabriel.sonsporcontato.core.Notifier
import br.com.gabriel.sonsporcontato.data.Repo

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        Notifier.criarCanais(this)
    }
}
