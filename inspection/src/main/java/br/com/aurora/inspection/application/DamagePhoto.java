package br.com.aurora.inspection.application;

import java.util.Arrays;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** A photo of the vehicle, as the policyholder or the inspector sent it. */
public final class DamagePhoto {

    private static final Set<String> MEDIA_TYPES = Set.of("image/jpeg", "image/png");

    private final byte[] content;
    private final String mediaType;

    public DamagePhoto(byte[] content, String mediaType) {
        if (!MEDIA_TYPES.contains(mediaType)) {
            throw new IllegalArgumentException("only JPEG and PNG photos: " + mediaType);
        }
        if (content.length == 0) {
            throw new IllegalArgumentException("the photo is empty");
        }
        this.content = content.clone();
        this.mediaType = mediaType;
    }

    public byte[] content() {
        return content.clone();
    }

    public String mediaType() {
        return mediaType;
    }

    @Override
    public String toString() {
        return "DamagePhoto[" + mediaType + ", " + content.length + " bytes]";
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof DamagePhoto photo
                && mediaType.equals(photo.mediaType)
                && Arrays.equals(content, photo.content);
    }

    @Override
    public int hashCode() {
        return 31 * mediaType.hashCode() + Arrays.hashCode(content);
    }
}
