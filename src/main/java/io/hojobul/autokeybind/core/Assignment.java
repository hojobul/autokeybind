package io.hojobul.autokeybind.core;

public record Assignment(BindingRequest request, KeyCandidate candidate, Status status) {
    public enum Status { ASSIGNED, NO_AVAILABLE_COMBINATION }
}
