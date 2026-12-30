package com.vitoria.transportes;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView texto = new TextView(this);
        texto.setText("¡Hola! Mi app de transportes funciona");
        texto.setTextSize(24);
        texto.setGravity(Gravity.CENTER);
        setContentView(texto);
    }
}
