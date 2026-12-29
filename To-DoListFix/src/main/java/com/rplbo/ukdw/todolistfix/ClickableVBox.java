package com.rplbo.ukdw.todolistfix;

import javafx.scene.AccessibleAction;
import javafx.scene.layout.VBox;

/** VBox yang bisa diklik, juga lewat perintah "Invoke" dari pembaca layar. VBox biasa mengabaikan perintah itu. */
public class ClickableVBox extends VBox {

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (action == AccessibleAction.FIRE) ShellChrome.invoke(this);
        else super.executeAccessibleAction(action, parameters);
    }
}
