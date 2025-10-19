package com.mygame.tiltdodge;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.FitViewport;

public class TiltDodgeGame extends ApplicationAdapter {

    enum GameState { START, PLAYING, GAME_OVER }

    private static final float WORLD_W = 800f;
    private static final float WORLD_H = 480f;

    private OrthographicCamera cam;
    private FitViewport viewport;
    private ShapeRenderer shapes;
    private SpriteBatch batch;
    private BitmapFont font;
    private GlyphLayout layout;

    // Player (nave)
    private float px, py, pw = 60f, ph = 16f;
    private float vx = 0f;
    private float friction = 0.90f;   // suavizado
    private float accelScale = 120f;   // sensibilidad acelerómetro

    // Meteoritos
    private static class Meteor { float x, y, r, vy; }
    private Array<Meteor> meteors = new Array<>();
    private float spawnTimer = 0f;
    private float spawnInterval = 0.8f;
    private float fallSpeed = 120f;
    private float difficultyTimer = 0f;

    // Estrellas (bonus)
    private static class Star { float x, y, r, vy; }
    private Array<Star> stars = new Array<>();
    private float starTimer = 0f;

    // Estado/score
    private GameState state = GameState.START;
    private float score = 0f;
    private int best = 0;
    private Preferences prefs;

    @Override public void create() {
        cam = new OrthographicCamera();
        viewport = new FitViewport(WORLD_W, WORLD_H, cam);
        shapes = new ShapeRenderer();
        batch = new SpriteBatch();
        font = new BitmapFont();
        layout = new GlyphLayout();

        prefs = Gdx.app.getPreferences("tiltdodge_prefs");
        best = prefs.getInteger("bestScore", 0);

        resetPlayer();
    }

    private void resetPlayer() {
        px = WORLD_W / 2f - pw / 2f;
        py = 40f;
        vx = 0f;
    }

    private void resetGame() {
        resetPlayer();
        meteors.clear();
        stars.clear();
        spawnTimer = 0f;
        starTimer = 0f;
        score = 0f;
        fallSpeed = 120f;
        spawnInterval = 0.8f;
        difficultyTimer = 0f;
        state = GameState.START;
    }

    @Override public void render() {
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 1/30f);

        if (state == GameState.START) {
            if (Gdx.input.justTouched()) state = GameState.PLAYING;
        } else if (state == GameState.PLAYING) {
            updatePlaying(dt);
        } else if (state == GameState.GAME_OVER) {
            if (Gdx.input.justTouched()) {
                resetGame();
                state = GameState.PLAYING;
            }
        }

        // Clear + draw
        Gdx.gl.glClearColor(0.07f, 0.08f, 0.1f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        cam.update();

        shapes.setProjectionMatrix(cam.combined);
        batch.setProjectionMatrix(cam.combined);

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        // banda superior para que no te aburras de fondo plano
        shapes.setColor(0f, 0.6f, 0.2f, 1f);
        shapes.rect(0, WORLD_H - 8, WORLD_W, 8);

        // player
        shapes.setColor(0.2f, 0.7f, 1f, 1f);
        shapes.rect(px, py, pw, ph);

        // meteoritos
        shapes.setColor(0.9f, 0.25f, 0.2f, 1f);
        for (Meteor m : meteors) shapes.circle(m.x, m.y, m.r);

        // estrellas
        shapes.setColor(1f, 0.9f, 0.1f, 1f);
        for (Star s : stars) shapes.circle(s.x, s.y, s.r);
        shapes.end();

        batch.begin();
        if (state == GameState.START) {
            drawCentered("Inclina el celular para mover la nave. Toca para empezar.", WORLD_H/2f + 30f);
            drawCentered("Evita los meteoritos. Sube tu SCORE.", WORLD_H/2f - 10f);
        }
        if (state == GameState.PLAYING) {
            font.draw(batch, "SCORE: " + (int)score, 20, WORLD_H - 20);
            font.draw(batch, "BEST: " + best, WORLD_W - 140, WORLD_H - 20);
        }
        if (state == GameState.GAME_OVER) {
            drawCentered("GAME OVER", WORLD_H/2f + 40f);
            drawCentered("SCORE: " + (int)score + "   BEST: " + best, WORLD_H/2f);
            drawCentered("Toca para reiniciar", WORLD_H/2f - 40f);
        }
        batch.end();
    }

    private void updatePlaying(float dt) {
        // usamos inclinación lateral Y para mover en X. Cambia signo si tu teléfono lo invierte.
        float ay = Gdx.input.getAccelerometerY();
        vx += (-ay) * accelScale * dt;
        vx *= friction;
        px += vx * dt;

        if (px < 0) px = 0;
        if (px + pw > WORLD_W) px = WORLD_W - pw;

        // dificultad y spawns
        spawnTimer += dt;
        starTimer += dt;
        difficultyTimer += dt;

        if (difficultyTimer > 4f) {
            difficultyTimer = 0f;
            fallSpeed += 18f;
            spawnInterval = Math.max(0.35f, spawnInterval - 0.05f);
        }
        if (spawnTimer >= spawnInterval) { spawnTimer = 0f; spawnMeteor(); }
        if (starTimer >= 2.5f) {
            starTimer = 0f;
            if (MathUtils.randomBoolean(0.45f)) spawnStar();
        }

        // mover y colisionar
        for (int i = meteors.size - 1; i >= 0; i--) {
            Meteor m = meteors.get(i);
            m.y -= m.vy * dt;
            if (m.y + m.r < 0) { meteors.removeIndex(i); continue; }
            if (overlapsCircleRect(m.x, m.y, m.r, px, py, pw, ph)) { gameOver(); return; }
        }
        for (int i = stars.size - 1; i >= 0; i--) {
            Star s = stars.get(i);
            s.y -= s.vy * dt;
            if (s.y + s.r < 0) { stars.removeIndex(i); continue; }
            if (overlapsCircleRect(s.x, s.y, s.r, px, py, pw, ph)) { score += 5; stars.removeIndex(i); }
        }

        score += dt;
    }

    private void spawnMeteor() {
        Meteor m = new Meteor();
        m.r = MathUtils.random(10f, 24f);
        m.x = MathUtils.random(m.r, WORLD_W - m.r);
        m.y = WORLD_H + m.r + 5f;
        m.vy = fallSpeed + MathUtils.random(-10f, 40f);
        meteors.add(m);
    }

    private void spawnStar() {
        Star s = new Star();
        s.r = 8f;
        s.x = MathUtils.random(s.r, WORLD_W - s.r);
        s.y = WORLD_H + s.r + 5f;
        s.vy = fallSpeed * 0.85f;
        stars.add(s);
    }

    private void gameOver() {
        int finalScore = (int)score;
        if (finalScore > best) {
            best = finalScore;
            prefs.putInteger("bestScore", best);
            prefs.flush();
        }
        state = GameState.GAME_OVER;
    }

    private boolean overlapsCircleRect(float cx, float cy, float cr,
                                       float rx, float ry, float rw, float rh) {
        float nx = MathUtils.clamp(cx, rx, rx + rw);
        float ny = MathUtils.clamp(cy, ry, ry + rh);
        float dx = cx - nx, dy = cy - ny;
        return dx*dx + dy*dy <= cr*cr;
    }

    private void drawCentered(String text, float y) {
        layout.setText(font, text);
        float x = (WORLD_W - layout.width) / 2f;
        font.draw(batch, layout, x, y);
    }

    @Override public void resize(int w, int h) { viewport.update(w, h, true); }
    @Override public void dispose() { shapes.dispose(); batch.dispose(); font.dispose(); }
}
