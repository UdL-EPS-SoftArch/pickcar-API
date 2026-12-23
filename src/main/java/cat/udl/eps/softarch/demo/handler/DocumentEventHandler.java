package cat.udl.eps.softarch.demo.handler;

import cat.udl.eps.softarch.demo.domain.Document;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.DocumentRepository;
import org.springframework.data.rest.core.RepositoryConstraintViolationException;
import org.springframework.data.rest.core.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.Errors;

@Component
@RepositoryEventHandler
public class DocumentEventHandler {
    final DocumentRepository documentRepository;

    public DocumentEventHandler(DocumentRepository documentRepository) {
        this.documentRepository = documentRepository;
    }

    @HandleBeforeCreate
    public void handleDocumentPreCreate(Document document) {
        // File type and size (max 10 MB) validation, reported as 400 Bad Request
        String contentType = document.getContentType();
        if (contentType == null || !isAllowedContentType(contentType)) {
            reject(document, "contentType", "Invalid file type: " + contentType);
        }

        Long fileSize = document.getFileSize();
        if (fileSize == null || fileSize > 10_485_760) { // 10 MB in bytes
            reject(document, "fileSize", "File size exceeds the maximum allowed size of 10 MB");
        }

        User uploader = (User) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        document.setUploadedBy(uploader);
        document.setStatus(Document.Status.UPLOADED);
    }
    
    private static void reject(Document document, String field, String message) {
        Errors errors = new BeanPropertyBindingResult(document, "document");
        errors.rejectValue(field, "invalid", message);
        throw new RepositoryConstraintViolationException(errors);
    }

    private boolean isAllowedContentType(String contentType) {
        // Allow common image and PDF file types
        return contentType.equals("image/jpeg") ||
               contentType.equals("image/png") ||
               contentType.equals("image/gif") ||
               contentType.equals("application/pdf") ||
               contentType.equals("application/msword") ||
               contentType.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    }

    // Stored documents are immutable for their uploader; only an admin can review them
    @HandleBeforeSave
    public void handleDocumentPreSave(Document document) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = authentication.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (!isAdmin) {
            throw new AccessDeniedException("Only an admin can modify a document");
        }
    }
}
