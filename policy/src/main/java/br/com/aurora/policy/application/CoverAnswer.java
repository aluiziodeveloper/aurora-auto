package br.com.aurora.policy.application;

/** RN01, in the words of the policy context: does a policy cover an event of a vehicle on a date. */
public enum CoverAnswer {
    COVERED,
    UNKNOWN_POLICY,
    OUTSIDE_PERIOD,
    OTHER_VEHICLE
}
