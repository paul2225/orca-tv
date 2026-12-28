package tv.orca.minimal;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.drawable.StateListDrawable;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;

/** Shared focus treatment for input, confirmations and status dialogs. */
final class Prompt extends AlertDialog.Builder {
    private final Home home;
    Prompt(Home home){super(home,android.R.style.Theme_Material_Dialog_Alert);this.home=home;}

    @Override public AlertDialog show(){
        AlertDialog dialog=super.show();
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(Panel.background(0xf5142133,home.px(30)));
        window.setDimAmount(.42f);
        TextView message=dialog.findViewById(android.R.id.message);
        if(message!=null)message.setTextColor(0xffbbdcfa);
        int[] focus={android.R.attr.state_focused};
        int[] normal={};
        for(int id:new int[]{-1,-2,-3}){
            Button button=dialog.getButton(id);
            if(button==null)continue;
            StateListDrawable bg=new StateListDrawable();
            bg.addState(focus,Panel.background(0xffe3f2ff,home.px(16)));
            bg.addState(normal,Panel.background(0,0));
            button.setBackground(bg);
            button.setAllCaps(false);
            button.setTextColor(new ColorStateList(new int[][]{focus,normal},new int[]{0xff142133,0xffbbdcfa}));
        }
        return dialog;
    }
}
