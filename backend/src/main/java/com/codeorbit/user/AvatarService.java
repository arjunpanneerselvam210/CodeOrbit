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
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final boolean databaseStorage;
    public AvatarService(@Value("${app.upload-dir}") String directory, ProfileRepository profiles,
                         org.springframework.jdbc.core.JdbcTemplate jdbc,
                         @Value("${app.avatar-storage:filesystem}") String storage) {
        this.directory = Path.of(directory).toAbsolutePath();
        this.profiles = profiles;
        this.jdbc = jdbc;
        this.databaseStorage = "database".equals(storage);
        if (!databaseStorage && !"filesystem".equals(storage)) throw new IllegalArgumentException("Invalid avatar storage");
    }

    @Transactional
    public ProfileView upload(long id, MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > 2 * 1024 * 1024)
            throw new ResponseStatusException(BAD_REQUEST, "Choose an image between 1 byte and 2 MB");
        String type = inspect(file);
        if (databaseStorage) {
            UserProfile profile = profiles.lockByUserId(id);
            byte[] bytes = file.getBytes();
            int updated = jdbc.update("update avatar_blobs set image_data=? where user_id=?", bytes, id);
            if (updated == 0) jdbc.update("insert into avatar_blobs (user_id,image_data) values (?,?)", id, bytes);
            profile.setAvatarUrl(UUID.randomUUID() + "." + type);
            return ProfileView.from(profile);
        }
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
    public record StoredAvatar(org.springframework.core.io.Resource resource, org.springframework.http.MediaType type) {}
    public StoredAvatar current(long id) {
        String name = profiles.findByUserId(id).getAvatarUrl();
        if (name == null) throw new ResponseStatusException(NOT_FOUND, "Avatar unavailable");
        var type = org.springframework.http.MediaTypeFactory.getMediaType(name).orElse(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM);
        if (databaseStorage) {
            var rows=jdbc.query("select image_data from avatar_blobs where user_id=?", (rs,n)->rs.getBytes(1),id);
            if (!rows.isEmpty()) return new StoredAvatar(new org.springframework.core.io.ByteArrayResource(rows.get(0)), type);
        }
        Path path=directory.resolve(name);
        if (!Files.isRegularFile(path)) throw new ResponseStatusException(NOT_FOUND, "Avatar unavailable");
        return new StoredAvatar(new org.springframework.core.io.FileSystemResource(path),type);
    }
    private ResponseStatusException invalid() {
        return new ResponseStatusException(BAD_REQUEST, "Choose a valid PNG, JPEG or WebP image up to 16 megapixels");
    }
}
