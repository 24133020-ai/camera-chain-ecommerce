package com.camerachain.dto;

import java.util.ArrayList;
import java.util.List;

public class MenuCategory {
    private final String name;
    private final String slug;
    private final List<MenuCategory> children = new ArrayList<>();

    public MenuCategory(String name, String slug) {
        this.name = name;
        this.slug = slug;
    }

    public String getName() { return name; }
    public String getSlug() { return slug; }
    public List<MenuCategory> getChildren() { return children; }
}
