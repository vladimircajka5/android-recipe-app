package com.siit.recipeapp.ui.cooking;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import androidx.core.widget.NestedScrollView;

import com.siit.recipeapp.R;

// S1 Razdvaja horizontalnu navigaciju od vertikalnog skrolovanja.
public class CookingSwipeScrollView extends NestedScrollView {

    // Svojstva

    private final int touchSlop;
    private final float swipeDistance;
    private float startX;
    private float startY;
    private boolean tracking;
    private boolean verticalGesture;

    // Veze

    private Runnable next;
    private Runnable previous;


    // Constructor

    public CookingSwipeScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        swipeDistance = 72 * getResources().getDisplayMetrics().density;
    }



    // ===== Akcije navigacije =====

    public void setSwipeActions(Runnable next, Runnable previous) {
        this.next = next;
        this.previous = previous;
    }


    // ===== Dimenzije =====

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        View card = findViewById(R.id.card_cooking_step);
        View content = findViewById(R.id.ll_cooking_content);

        if (card == null || content == null || content.getVisibility() != VISIBLE
                || MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) {
            super.onMeasure(widthSpec, heightSpec);
            return;
        }

        // Prvo izmeri prirodnu visinu svih kartica.
        setCardHeight(card, content, ViewGroup.LayoutParams.WRAP_CONTENT);
        super.onMeasure(widthSpec, heightSpec);

        View container = getChildAt(0);
        int otherHeight = content.getMeasuredHeight() - card.getMeasuredHeight()
                + container.getPaddingTop() + container.getPaddingBottom()
                + getPaddingTop() + getPaddingBottom();
        int available = MeasureSpec.getSize(heightSpec) - otherHeight;
        // Na malim ekranima spoljasnji scroll ostaje rezervna opcija.
        int minimum = Math.round(132 * getResources().getDisplayMetrics().density);
        int limit = Math.max(minimum, available);

        if (card.getMeasuredHeight() > limit) {
            setCardHeight(card, content, limit);
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private void setCardHeight(View card, View content, int height) {
        if (card.getLayoutParams().height == height) return;
        card.getLayoutParams().height = height;
        card.forceLayout();
        content.forceLayout();
        getChildAt(0).forceLayout();
    }


    // ===== Pokreti =====

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        // Pracenje pocetka, pravca i kraja pokreta
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = event.getX();
                startY = event.getY();
                tracking = true;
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

}
