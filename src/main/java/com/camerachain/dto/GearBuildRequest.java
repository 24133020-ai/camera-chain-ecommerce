package com.camerachain.dto;

public class GearBuildRequest {
    private String name;
    private Long bodyId;
    private Long lensId;
    private Long adapterId;
    private Long flashId;
    private Long filterId;
    private Long accessoryId;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Long getBodyId() { return bodyId; }
    public void setBodyId(Long bodyId) { this.bodyId = bodyId; }
    public Long getLensId() { return lensId; }
    public void setLensId(Long lensId) { this.lensId = lensId; }
    public Long getAdapterId() { return adapterId; }
    public void setAdapterId(Long adapterId) { this.adapterId = adapterId; }
    public Long getFlashId() { return flashId; }
    public void setFlashId(Long flashId) { this.flashId = flashId; }
    public Long getFilterId() { return filterId; }
    public void setFilterId(Long filterId) { this.filterId = filterId; }
    public Long getAccessoryId() { return accessoryId; }
    public void setAccessoryId(Long accessoryId) { this.accessoryId = accessoryId; }
}
