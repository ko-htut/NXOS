package dev.nx1.car

import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * NX Drive View on the car screen. The navigation template gives us the whole map surface;
 * Android Auto draws only its own chrome (action strip) on top.
 */
class DriveScreen(carContext: CarContext) : Screen(carContext) {
    private val renderer = DriveRenderer()

    init {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(renderer)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = renderer.shutdown()
        })
    }

    override fun onGetTemplate(): Template {
        val view = Action.Builder()
            .setTitle(renderer.viewName)
            .setOnClickListener { renderer.nextView(); invalidate() }
            .build()
        return NavigationTemplate.Builder()
            .setActionStrip(ActionStrip.Builder().addAction(view).build())
            .build()
    }
}
