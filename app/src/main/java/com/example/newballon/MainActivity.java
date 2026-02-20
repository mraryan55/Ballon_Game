package com.example.newballon;   // apna package name yaha dalna

import android.app.Activity;
import android.os.Bundle;

import com.example.newballon.GameView;

public class MainActivity extends Activity {

    private GameView gameView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ✅ Create and set GameView as content
        gameView = new GameView(this);
        setContentView(gameView);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // ✅ Resume game loop
        if (gameView != null) {
            gameView.resume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // ✅ Pause game loop
        if (gameView != null) {
            gameView.pause();
        }
    }
}