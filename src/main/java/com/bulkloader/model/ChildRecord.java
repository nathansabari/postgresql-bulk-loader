package com.bulkloader.model;

public class ChildRecord {
    private Long id;
    private Long parentId;
    private String tableName;
    private String childColumn1;
    private String childColumn2;
    private Integer childColumn3;

    public ChildRecord() {
    }

    public ChildRecord(Long parentId, String tableName, String childColumn1, String childColumn2, Integer childColumn3) {
        this.parentId = parentId;
        this.tableName = tableName;
        this.childColumn1 = childColumn1;
        this.childColumn2 = childColumn2;
        this.childColumn3 = childColumn3;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public String getTableName() {
        return tableName;
    }

    public void setTableName(String tableName) {
        this.tableName = tableName;
    }

    public String getChildColumn1() {
        return childColumn1;
    }

    public void setChildColumn1(String childColumn1) {
        this.childColumn1 = childColumn1;
    }

    public String getChildColumn2() {
        return childColumn2;
    }

    public void setChildColumn2(String childColumn2) {
        this.childColumn2 = childColumn2;
    }

    public Integer getChildColumn3() {
        return childColumn3;
    }

    public void setChildColumn3(Integer childColumn3) {
        this.childColumn3 = childColumn3;
    }
}
