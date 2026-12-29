package com.rplbo.ukdw.todolistfix;

import javafx.scene.AccessibleAction;
import javafx.scene.layout.HBox;

/** HBox yang bisa diklik, juga lewat perintah "Invoke" dari pembaca layar. HBox biasa mengabaikan perintah itu. */
public class ClickableHBox extends HBox {

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (action == AccessibleAction.FIRE) ShellChrome.invoke(this);
        else super.executeAccessibleAction(action, parameters);
    }
}
