package com.sescam.radiodiagnostics.common.communication;

public class SurveyAlreadySubmittedException extends RuntimeException {
    public SurveyAlreadySubmittedException(String message) { super(message); }
}
