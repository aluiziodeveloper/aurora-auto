package br.com.aurora.knowledge.domain;

import java.util.List;

/**
 * RN03 in the index. Each passage says who reads it: everyone, or the policyholder of one policy. A reader finds only
 * the passages they may read; a passage that says nothing is read by nobody.
 */
public final class AccessPolicy {

    /** A passage everyone reads: the conditions and the regulations of the corpus. */
    public static final String PUBLIC = "public";

    private AccessPolicy() {}

    /** A passage only the policyholder of this policy reads, like the report of one of their claims. */
    public static String ofPolicy(String policyNumber) {
        return "policy:" + policyNumber;
    }

    /** Who a reader is, as the passages say it. */
    public static List<String> readableBy(Reader reader) {
        String policyNumber = reader.policyNumber();
        return policyNumber == null ? List.of(PUBLIC) : List.of(PUBLIC, ofPolicy(policyNumber));
    }
}
