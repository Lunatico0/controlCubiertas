package com.codebypittana.tireops;

import android.os.Bundle;
import android.webkit.WebView;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Los plugins locales se registran ANTES de super.onCreate: ahí se arma el bridge.
        registerPlugin(TireOpsNativePlugin.class);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        // Sin el plugin App de Capacitor, el botón atrás cierra la Activity de una. En la tablet
        // del taller eso es perder la pantalla en la que estaban: atrás navega el historial del
        // WebView y, cuando ya no hay a dónde volver, manda la app al fondo sin matarla.
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                WebView webView = getBridge() != null ? getBridge().getWebView() : null;
                if (webView != null && webView.canGoBack()) {
                    webView.goBack();
                } else {
                    moveTaskToBack(true);
                }
            }
        });
    }
}
