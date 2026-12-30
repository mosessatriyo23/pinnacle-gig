package com.rplbo.ukdw.todolistfix;

import javafx.beans.binding.Bindings;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;

/**
 * Ikon garis dari kanvas 24x24, digambar dalam kotak berukuran tetap. SVGPath biasa hanya selebar gambarnya,
 * sehingga jarak ikon ke teks tombol berbeda-beda. Warna garisnya diatur lewat kelas gaya, misalnya "btn-glyph".
 */
public final class Icon extends Region {

    private static final double CANVAS = 24;

    private final SVGPath path = new SVGPath();
    private final DoubleProperty size = new SimpleDoubleProperty(this, "size");

    public Icon() {
        Scale scale = new Scale();
        scale.xProperty().bind(size.divide(CANVAS));
        scale.yProperty().bind(size.divide(CANVAS));
        path.getTransforms().add(scale);
        path.setManaged(false);
        Bindings.bindContent(path.getStyleClass(), getStyleClass());
        getChildren().add(path);
        size.addListener((o, was, now) -> {
            setMinSize(now.doubleValue(), now.doubleValue());
            setPrefSize(now.doubleValue(), now.doubleValue());
            setMaxSize(now.doubleValue(), now.doubleValue());
        });
        setSize(16);
    }

    public Icon(String content, double size, String styleClass) {
        this();
        setContent(content);
        setSize(size);
        getStyleClass().add(styleClass);
    }

    public String getContent() { return path.getContent(); }
    public void setContent(String content) { path.setContent(content); }

    public double getSize() { return size.get(); }
    public void setSize(double value) { size.set(value); }
}
