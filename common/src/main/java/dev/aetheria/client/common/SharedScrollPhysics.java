package dev.aetheria.client.common;

public final class SharedScrollPhysics {
    private static final float MAX_OVERSCROLL = 54.0F;
    private static final float WHEEL_IMPULSE = 540.0F;
    private static final float MAX_VELOCITY = 3800.0F;
    private static final float FRICTION_RATE = 8.8F;
    private static final float SPRING_K = 225.0F;
    private static final float SPRING_DAMP = 28.5F;

    private float pos = 0.0F;
    private float velocity = 0.0F;
    private float maxScroll = 0.0F;
    private boolean dragging = false;

    public void reset() {
        pos = 0.0F;
        velocity = 0.0F;
    }

    public void setMaxScroll(float max) {
        this.maxScroll = Math.max(0.0F, max);
        if (this.maxScroll == 0.0F && Math.abs(pos) < 0.5F && Math.abs(velocity) < 5.0F) {
            pos = 0.0F;
            velocity = 0.0F;
        }
    }

    public float maxScroll() { return maxScroll; }
    public float pos() { return pos; }
    public int posInt() { return Math.round(pos); }
    public float velocity() { return Math.abs(velocity); }

    public void onWheel(double scrollY, boolean animEnabled) {
        if (scrollY == 0.0) return;
        float delta = (float) (-scrollY);
        if (!animEnabled) {
            pos = Math.max(0.0F, Math.min(maxScroll, pos + delta * 34.0F));
            velocity = 0.0F;
            return;
        }
        float resist = 1.0F;
        if (pos < 0.0F && delta < 0.0F) {
            resist = 1.0F / (1.0F + (-pos) * 0.045F);
        } else if (pos > maxScroll && delta > 0.0F) {
            resist = 1.0F / (1.0F + (pos - maxScroll) * 0.045F);
        }
        velocity += delta * WHEEL_IMPULSE * resist;
        if (velocity > MAX_VELOCITY) velocity = MAX_VELOCITY;
        else if (velocity < -MAX_VELOCITY) velocity = -MAX_VELOCITY;
    }

    public void setDragNormalized(double pct) {
        dragging = true;
        velocity = 0.0F;
        pos = (float) (Math.max(0.0, Math.min(1.0, pct)) * maxScroll);
    }

    public void endDrag() { dragging = false; }

    public void step(float dt, boolean animEnabled) {
        if (!animEnabled) {
            pos = Math.max(0.0F, Math.min(maxScroll, pos));
            velocity = 0.0F;
            return;
        }
        if (dragging) return;
        float sdt = Math.min(0.04F, Math.max(0.001F, dt));

        if (pos < 0.0F || pos > maxScroll) {
            float over = (pos < 0.0F) ? pos : (pos - maxScroll);
            if ((over < 0.0F && velocity < 0.0F) || (over > 0.0F && velocity > 0.0F)) {
                velocity *= (float) Math.exp(-sdt * 22.0);
            }
            float accel = -SPRING_K * over - SPRING_DAMP * velocity;
            velocity += accel * sdt;
            pos += velocity * sdt;
            if (pos < -MAX_OVERSCROLL) { pos = -MAX_OVERSCROLL; if (velocity < 0.0F) velocity = 0.0F; }
            else if (pos > maxScroll + MAX_OVERSCROLL) { pos = maxScroll + MAX_OVERSCROLL; if (velocity > 0.0F) velocity = 0.0F; }

            float newOver = (pos < 0.0F) ? pos : (pos > maxScroll ? (pos - maxScroll) : 0.0F);
            if (Math.abs(newOver) < 0.25F && Math.abs(velocity) < 4.0F) {
                pos = (pos < 0.0F) ? 0.0F : maxScroll;
                velocity = 0.0F;
            }
        } else {
            pos += velocity * sdt;
            velocity *= (float) Math.exp(-sdt * FRICTION_RATE);
            if (Math.abs(velocity) < 3.5F) velocity = 0.0F;
        }
    }

    public void drawThumb(UiBridge.UiDraw g, int x, int y, int w, int viewH, int totalH, int trackCol, int thumbCol) {
        if (maxScroll <= 0.0F || totalH <= viewH) return;
        g.drawRoundedRect(x, y, w, viewH, w / 2, trackCol);
        int baseThumbH = Math.max(18, (viewH * viewH) / Math.max(1, totalH));
        float over = (pos < 0.0F) ? -pos : (pos > maxScroll ? (pos - maxScroll) : 0.0F);
        int thumbH = Math.max(10, Math.round(baseThumbH * (1.0F / (1.0F + over * 0.025F))));
        float norm = Math.max(0.0F, Math.min(1.0F, pos / Math.max(1.0F, maxScroll)));
        int ty = y + Math.round((viewH - thumbH) * norm);
        g.drawRoundedRect(x, ty, w, thumbH, w / 2, thumbCol);
    }
}