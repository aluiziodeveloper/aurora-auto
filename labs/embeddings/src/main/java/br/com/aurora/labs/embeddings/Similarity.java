package br.com.aurora.labs.embeddings;

/** How close two embeddings are in meaning: the cosine of the angle between them. */
final class Similarity {

    private Similarity() {}

    static double cosine(float[] a, float[] b) {
        if (a.length != b.length) {
            // Vectors of two models live in two different spaces, even when they have the same size.
            throw new IllegalArgumentException("vectors of different sizes: " + a.length + " and " + b.length);
        }
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0 || normB == 0) {
            throw new IllegalArgumentException("a vector of zeros has no direction");
        }
        // The dot product divided by both lengths: only the direction counts.
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
