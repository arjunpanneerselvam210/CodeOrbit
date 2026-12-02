package com.codeorbit.user;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class AvatarService {
    private final Path directory;
    private final ProfileRepository profiles;
    public AvatarService(@Value("${app.upload-dir}") String directory, ProfileRepository profiles) {
        this.directory = Path.of(directory).toAbsolutePath();
        this.profiles = profiles;
    }

    @Transactional
    public ProfileView upload(long id, MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > 2 * 1024 * 1024)
            throw new ResponseStatusException(BAD_REQUEST, "Choose an image between 1 byte and 2 MB");
        String type = inspect(file);
        Files.createDirectories(directory);
        Path path = directory.resolve(UUID.randomUUID() + "." + type);
        UserProfile profile = profiles.lockByUserId(id);
        String previous = profile.getAvatarUrl();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                String obsolete = status == STATUS_COMMITTED ? previous : path.getFileName().toString();
                if (obsolete != null) directory.resolve(obsolete).toFile().delete();
            }
        });
        try (InputStream in = file.getInputStream()) { Files.copy(in, path); }
        profile.setAvatarUrl(path.getFileName().toString());
        return ProfileView.from(profile);
    }

    private String inspect(MultipartFile file) throws IOException {
        try (InputStream source = file.getInputStream(); ImageInputStream in = ImageIO.createImageInputStream(source)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw invalid();
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!Set.of("jpeg", "png", "webp").contains(format)) throw invalid();
                reader.setInput(in);
                if ((long)reader.getWidth(0) * reader.getHeight(0) > 16000000) throw invalid();
                reader.read(0);
                return format;
            } finally { reader.dispose(); }
        } catch (IOException | IllegalArgumentException e) { throw invalid(); }
    }
    public Path current(long id) {
        String name = profiles.findByUserId(id).getAvatarUrl();
        if (name == null || !Files.isRegularFile(directory.resolve(name)))
            throw new ResponseStatusException(NOT_FOUND, "Avatar unavailable");
        return directory.resolve(name);
    }
    private ResponseStatusException invalid() {
        return new ResponseStatusException(BAD_REQUEST, "Choose a valid PNG, JPEG or WebP image up to 16 megapixels");
    }
}
