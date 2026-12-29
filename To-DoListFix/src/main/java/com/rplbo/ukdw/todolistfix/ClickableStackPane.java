package com.rplbo.ukdw.todolistfix;

import javafx.scene.AccessibleAction;
import javafx.scene.layout.StackPane;

/** StackPane yang bisa diklik, juga lewat perintah "Invoke" dari pembaca layar. StackPane biasa mengabaikan perintah itu. */
public class ClickableStackPane extends StackPane {

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (action == AccessibleAction.FIRE) ShellChrome.invoke(this);
        else super.executeAccessibleAction(action, parameters);
    }
}
