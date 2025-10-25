package com.bulkloader.model;

import java.util.ArrayList;
import java.util.List;

public class ParentRecord {
    private Long id;
    private Long sourceId;
    private String column1;
    private String column2;
    private String column3;
    private Integer column4;
    private List<ChildRecord> childRecords;

    public ParentRecord() {
        this.childRecords = new ArrayList<>();
    }

    public ParentRecord(Long sourceId, String column1, String column2, String column3, Integer column4) {
        this.sourceId = sourceId;
        this.column1 = column1;
        this.column2 = column2;
        this.column3 = column3;
        this.column4 = column4;
        this.childRecords = new ArrayList<>();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSourceId() {
        return sourceId;
    }

    public void setSourceId(Long sourceId) {
        this.sourceId = sourceId;
    }

    public String getColumn1() {
        return column1;
    }

    public void setColumn1(String column1) {
        this.column1 = column1;
    }

    public String getColumn2() {
        return column2;
    }

    public void setColumn2(String column2) {
        this.column2 = column2;
    }

    public String getColumn3() {
        return column3;
    }

    public void setColumn3(String column3) {
        this.column3 = column3;
    }

    public Integer getColumn4() {
        return column4;
    }

    public void setColumn4(Integer column4) {
        this.column4 = column4;
    }

    public List<ChildRecord> getChildRecords() {
        return childRecords;
    }

    public void setChildRecords(List<ChildRecord> childRecords) {
        this.childRecords = childRecords;
    }

    public void addChildRecord(ChildRecord childRecord) {
        this.childRecords.add(childRecord);
    }
}
