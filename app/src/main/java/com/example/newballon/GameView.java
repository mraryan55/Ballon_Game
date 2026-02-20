package com.example.newballon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class GameView extends View implements Runnable {
    private static final int FPS = 60;
    private static final long FRAME_DELAY_MS = 1000L / FPS;

    private float width, height;
    private final Random rnd = new Random();

    private Balloon balloon;
    private final List<CirclePoint> circles = new ArrayList<>();
    private final List<RawObstacle> raws = new ArrayList<>();
    private Magnet magnetIcon;
    private Shield shieldIcon;
    private int score = 0;
    private boolean gameOver = false;

    private float targetX = -1f;

    private long magnetUntil = 0, shieldUntil = 0;
    private long lastCircleSpawn = 0, lastRawSpawn = 0, lastPowerSpawn = 0;
    private long startTime = 0;   // difficulty scaling

    private boolean running = false;
    private Thread loopThread;

    private Bitmap bmpBalloon, bmpCircle, bmpMagnet, bmpShield, bmpRaw1, bmpRaw2, bmpRaw3, bmpRaw4;

    public GameView(Context context) { super(context); init(); }
    public GameView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() { setBackgroundColor(0xFFFFFFFF); setFocusable(true); setClickable(true); }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        width = w; height = h;

        // Balloon size triple (original 0.045f → now 0.12f)
        float ballR = Math.min(width, height) * 0.12f;
        bmpBalloon = loadScaled(
                R.drawable.ballon,
                (int)(ballR*1.5f),   // width kam (slim balloon)
                (int)(ballR*2f)      // height same
        );

        float circleR = Math.min(width, height) * 0.02f;
        bmpCircle = loadScaled(R.drawable.circle, (int)(circleR*2), (int)(circleR*2));

        float powerR = Math.min(width, height) * 0.035f;
        bmpMagnet = loadScaled(R.drawable.magnet, (int)(powerR*2), (int)(powerR*2));
        bmpShield = loadScaled(R.drawable.shield, (int)(powerR*2), (int)(powerR*2));

        bmpRaw1 = BitmapFactory.decodeResource(getResources(), R.drawable.raw1);
        bmpRaw2 = BitmapFactory.decodeResource(getResources(), R.drawable.raw2);
        bmpRaw3 = BitmapFactory.decodeResource(getResources(), R.drawable.raw1);
        bmpRaw4 = BitmapFactory.decodeResource(getResources(), R.drawable.raw2);

        resetGame();
    }

    private Bitmap loadScaled(int resId, int w, int h) {
        Bitmap src = BitmapFactory.decodeResource(getResources(), resId);
        return Bitmap.createScaledBitmap(src, Math.max(1, w), Math.max(1, h), true);
    }

    private void resetGame() {
        score = 0; gameOver = false;
        float radius = Math.min(width, height) * 0.12f; // triple size
        balloon = new Balloon(width * 0.5f, height * 0.5f, radius);
        targetX = -1f;
        circles.clear(); raws.clear(); magnetIcon = null; shieldIcon = null;
        magnetUntil = shieldUntil = 0;
        lastCircleSpawn = lastRawSpawn = lastPowerSpawn = 0;
        startTime = System.currentTimeMillis();
    }

    private float difficultyFactor(long now) {
        // every 10s speed increases slightly
        return 1f + (now - startTime) / 10000f * 0.1f;
    }


    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = System.currentTimeMillis();
        if (!gameOver) update(now);

        // Draw circles
        for (CirclePoint c : circles) {
            canvas.drawBitmap(bmpCircle,
                    c.x - bmpCircle.getWidth()/2f,
                    c.y - bmpCircle.getHeight()/2f,
                    null);
        }

        // Draw powerups
        if (magnetIcon != null && now >= magnetUntil) {
            canvas.drawBitmap(bmpMagnet,
                    magnetIcon.x - bmpMagnet.getWidth()/2f,
                    magnetIcon.y - bmpMagnet.getHeight()/2f,
                    null);
        }
        if (shieldIcon != null && now >= shieldUntil) {
            canvas.drawBitmap(bmpShield,
                    shieldIcon.x - bmpShield.getWidth()/2f,
                    shieldIcon.y - bmpShield.getHeight()/2f,
                    null);
        }

        // Draw obstacles
        for (RawObstacle r : raws) {
            Bitmap src = bmpForType(r.type);
            Bitmap scaled = Bitmap.createScaledBitmap(src, (int) r.rect.width(), (int) r.rect.height(), true);
            canvas.drawBitmap(scaled, r.rect.left, r.rect.top, null);
        }

        // Draw balloon
        canvas.drawBitmap(bmpBalloon,
                balloon.x - bmpBalloon.getWidth()/2f,
                balloon.y - bmpBalloon.getHeight()/2f,
                null);

        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF000000); p.setTextSize(sp(18)); p.setFakeBoldText(true);
        canvas.drawText("Score: " + score, dp(12), dp(28), p);
        if (gameOver) {
            String over = "Balloon Out! Tap to Restart";
            float tw = p.measureText(over);
            canvas.drawText(over, (width - tw)/2f, height*0.5f, p);
        }
    }    private void update(long now) {
        if (targetX >= 0) {
            balloon.x = targetX;
        }
        balloon.y = height * 0.5f;

        if (balloon.x < balloon.r) balloon.x = balloon.r;
        if (balloon.x > width - balloon.r) balloon.x = width - balloon.r;

        if (now - lastCircleSpawn > 1200) { spawnCircle(); lastCircleSpawn = now; }
        if (now - lastRawSpawn > 2500) { spawnRaw(); lastRawSpawn = now; }
        if (now - lastPowerSpawn > 6000) { spawnPowerUp(); lastPowerSpawn = now; }

        // Circles
        Iterator<CirclePoint> itC = circles.iterator();
        while (itC.hasNext()) {
            CirclePoint c = itC.next();
            c.y += height * 0.0022f * difficultyFactor(now);
            if (circleCollision(balloon.x, balloon.y, balloon.r, c.x, c.y, c.r)) {
                score++;
                itC.remove();
            } else if (c.y - c.r > height) itC.remove();
        }

        // Obstacles
        Iterator<RawObstacle> itR = raws.iterator();
        while (itR.hasNext()) {
            RawObstacle r = itR.next();
            float speed = height * (0.0025f + r.type * 0.0005f) * difficultyFactor(now);
            r.rect.offset(0, speed);
            if (rectCircleCollision(r.rect, balloon.x, balloon.y, balloon.r)) {
                if (System.currentTimeMillis() < shieldUntil) {
                    itR.remove();
                } else {
                    gameOver = true;
                }
            }
            if (r.rect.top > height) itR.remove();
        }

        // Magnet attraction
        if (System.currentTimeMillis() < magnetUntil) {
            for (CirclePoint c : circles) {
                float dx = balloon.x - c.x;
                float dy = balloon.y - c.y;
                float dist = (float)Math.sqrt(dx*dx + dy*dy);
                if (dist > 1) {
                    c.x += dx / dist * height * 0.01f;
                    c.y += dy / dist * height * 0.01f;
                }
            }
        }

        // Magnet icon
        if (magnetIcon != null && System.currentTimeMillis() >= magnetUntil) {
            magnetIcon.y += height * 0.002f;
            if (circleCollision(balloon.x, balloon.y, balloon.r, magnetIcon.x, magnetIcon.y, magnetIcon.r)) {
                magnetUntil = System.currentTimeMillis() + 6000;
            } else if (magnetIcon.y - magnetIcon.r > height) magnetIcon = null;
        }

        // Shield icon
        if (shieldIcon != null && System.currentTimeMillis() >= shieldUntil) {
            shieldIcon.y += height * 0.002f;
            if (circleCollision(balloon.x, balloon.y, balloon.r, shieldIcon.x, shieldIcon.y, shieldIcon.r)) {
                shieldUntil = System.currentTimeMillis() + 6000;
            } else if (shieldIcon.y - shieldIcon.r > height) shieldIcon = null;
        }
    }

    private void spawnCircle() {
        float r = Math.min(width, height) * 0.02f;
        float x = dp(8) + rnd.nextFloat() * (width - dp(16));
        float y = -r;
        circles.add(new CirclePoint(x, y, r));
    }

    private void spawnRaw() {
        int type = 1 + rnd.nextInt(4);
        float w = width * (0.12f + type * 0.03f);
        float h = dp(16) + type * dp(4);
        float x = rnd.nextFloat() * (width - w);
        float y = -h;
        raws.add(new RawObstacle(type, new RectF(x, y, x + w, y + h)));
    }

    private void spawnPowerUp() {
        boolean isMagnet = rnd.nextBoolean();
        float r = Math.min(width, height) * 0.035f;
        float x = dp(8) + rnd.nextFloat() * (width - dp(16));
        float y = -r;
        if (isMagnet) {
            magnetIcon = new Magnet(x, y, r);
        } else {
            shieldIcon = new Shield(x, y, r);
        }
    }

    private Bitmap bmpForType(int type) {
        switch (type) {
            case 1: return bmpRaw1;
            case 2: return bmpRaw2;
            case 3: return bmpRaw3;
            case 4: return bmpRaw4;
            default: return bmpRaw1;
        }
    }

    private boolean circleCollision(float x1, float y1, float r1,
                                    float x2, float y2, float r2) {
        float dx = x1 - x2;
        float dy = y1 - y2;
        float distSq = dx*dx + dy*dy;
        float rad = r1 + r2;
        return distSq <= rad*rad;
    }

    private boolean rectCircleCollision(RectF rect, float cx, float cy, float cr) {
        float closestX = Math.max(rect.left, Math.min(cx, rect.right));
        float closestY = Math.max(rect.top, Math.min(cy, rect.bottom));
        float dx = cx - closestX;
        float dy = cy - closestY;
        return (dx*dx + dy*dy) <= cr*cr;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float sp(float v) {
        return v * getResources().getDisplayMetrics().scaledDensity;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (gameOver && event.getAction() == MotionEvent.ACTION_DOWN) {
            resetGame();
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_MOVE ||
                event.getAction() == MotionEvent.ACTION_DOWN) {
            targetX = event.getX();
        }
        return true;
    }

    @Override
    public void run() {
        while (running) {
            try {
                Thread.sleep(FRAME_DELAY_MS);
            } catch (InterruptedException e) {
                break;
            }
            postInvalidate();
        }
    }

    public void resume() {
        if (loopThread == null || !running) {
            running = true;
            loopThread = new Thread(this, "GameLoop");
            loopThread.start();
        }
    }

    public void pause() {
        running = false;
        if (loopThread != null) {
            try { loopThread.join(); } catch (InterruptedException ignored) {}
            loopThread = null;
        }
    }

    public void start() {
        if (!running) {
            running = true;
            loopThread = new Thread(this);
            loopThread.start();
        }
    }

    public void stop() {
        running = false;
        if (loopThread != null) {
            loopThread.interrupt();
            loopThread = null;
        }
    }

    // ---------------- Helper Classes ----------------

    private static class Balloon {
        float x, y, r;
        Balloon(float x, float y, float r) {
            this.x = x; this.y = y; this.r = r;
        }
    }

    private static class CirclePoint {
        float x, y, r;
        CirclePoint(float x, float y, float r) {
            this.x = x; this.y = y; this.r = r;
        }
    }

    private static class RawObstacle {
        int type;
        RectF rect;
        RawObstacle(int type, RectF rect) {
            this.type = type; this.rect = rect;
        }
    }

    private static class Magnet {
        float x, y, r;
        Magnet(float x, float y, float r) {
            this.x = x; this.y = y; this.r = r;
        }
    }

    private static class Shield {
        float x, y, r;
        Shield(float x, float y, float r) {
            this.x = x; this.y = y; this.r = r;
        }
    }
}