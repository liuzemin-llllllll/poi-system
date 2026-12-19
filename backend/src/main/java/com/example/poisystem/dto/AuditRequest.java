package com.example.poisystem.dto;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

public class AuditRequest {
    private Long feedbackId;

    @NotNull(message = "审核状态不能为空")
    @Min(value = 1, message = "审核状态必须为1或2")
    @Max(value = 2, message = "审核状态必须为1或2")
    private Integer status;

    @Size(max = 500, message = "审核说明不能超过500字")
    private String auditNote;

    public Long getFeedbackId() {
        return feedbackId;
    }

    public void setFeedbackId(Long feedbackId) {
        this.feedbackId = feedbackId;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public String getAuditNote() {
        return auditNote;
    }

    public void setAuditNote(String auditNote) {
        this.auditNote = auditNote;
    }
}

