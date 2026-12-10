package com.hamza.mafia;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(WifiServerPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
