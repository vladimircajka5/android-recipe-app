package com.siit.recipeapp.ui.cooking;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

import com.siit.recipeapp.R;

// Razdvaja horizontalnu navigaciju od vertikalnog skrolovanja i galerije.
public class CookingSwipeScrollView extends ScrollView {

    private final int touchSlop;
    private final float swipeDistance;
    private float startX;
    private float startY;
    private boolean tracking;
    private boolean verticalGesture;
    private Runnable next;
    private Runnable previous;

    public CookingSwipeScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        swipeDistance = 72 * getResources().getDisplayMetrics().density;
    }

    public void setSwipeActions(Runnable next, Runnable previous) {
        this.next = next;
        this.previous = previous;
    }


    // ===== Pokreti =====

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = event.getX();
                startY = event.getY();
                tracking = !startsInScrollableGallery(event);
                verticalGesture = false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                tracking = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (tracking) {
                    float dx = Math.abs(event.getX() - startX);
                    float dy = Math.abs(event.getY() - startY);
                    if (dy > touchSlop && dy > dx) verticalGesture = true;
                }
                break;
            case MotionEvent.ACTION_UP:
                if (tracking && !verticalGesture && isHorizontalSwipe(event)) {
                    tracking = false;
                    // Prekida prethodnu obradu dodira pre promene prikazanog koraka.
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();

                    Runnable action = event.getX() < startX ? next : previous;
                    if (action != null) action.run();
                    return true;
                }
                tracking = false;
                break;
        }
        return super.dispatchTouchEvent(event);
    }

    private boolean isHorizontalSwipe(MotionEvent event) {
        float dx = Math.abs(event.getX() - startX);
        float dy = Math.abs(event.getY() - startY);
        return dx >= swipeDistance && dx > dy * 1.5f;
    }

    // Ako galerija ima vise fotografija, njen horizontalni pokret ima prednost.
    private boolean startsInScrollableGallery(MotionEvent event) {
        View gallery = findViewById(R.id.scroll_cooking_photos);
        if (gallery == null || !gallery.isShown()) return false;
        if (!gallery.canScrollHorizontally(-1) && !gallery.canScrollHorizontally(1)) return false;

        int[] location = new int[2];
        gallery.getLocationOnScreen(location);
        float x = event.getRawX();
        float y = event.getRawY();
        return x >= location[0] && x < location[0] + gallery.getWidth()
                && y >= location[1] && y < location[1] + gallery.getHeight();
    }
}
