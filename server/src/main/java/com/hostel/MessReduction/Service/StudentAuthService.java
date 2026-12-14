package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.InvalidCredentialsException;
import com.hostel.MessReduction.DTO.ReqDTO.CompleteProfileReqDTO;
import com.hostel.MessReduction.DTO.ReqDTO.HostelVerifyReqDTO;
import com.hostel.MessReduction.DTO.ReqDTO.StudentLoginReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.AuthResponseDTO;
import com.hostel.MessReduction.DTO.ResDTO.HostelVerifyResDTO;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.Entity.readonly.HostelStudent;
import com.hostel.MessReduction.Entity.readonly.HostelUser;
import com.hostel.MessReduction.Repo.HostelStudentRepository;
import com.hostel.MessReduction.Repo.HostelUserRepository;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
import com.hostel.MessReduction.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StudentAuthService {

    private static final Logger logger = LoggerFactory.getLogger(StudentAuthService.class);

    private final StudentDetailsRepo studentDetailsRepo;
    private final HostelUserRepository hostelUserRepository;
    private final HostelStudentRepository hostelStudentRepository;
    private final HostelDbReadService hostelDbReadService;
    private final StudentVerificationService studentVerificationService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final CentralIdentityService centralIdentityService;

    @Transactional
    public AuthResponseDTO login(StudentLoginReqDTO loginRequest) {
        if (loginRequest == null || loginRequest.getIdentifier() == null || loginRequest.getIdentifier().trim().isEmpty()
                || loginRequest.getPassword() == null || loginRequest.getPassword().trim().isEmpty()) {
            throw new InvalidCredentialsException("Invalid credentials. Please provide Register Number / Roll Number and Password.");
        }

        String identifier = loginRequest.getIdentifier().trim();
        String rawPassword = loginRequest.getPassword();

        // 1. Direct read-only lookup from hosteldb (when HOSTEL_DATABASE_URL is configured)
        if (hostelDbReadService != null && hostelDbReadService.isConfigured()) {
            Optional<HostelDbReadService.HostelUserRecord> directOpt = hostelDbReadService.findByIdentifier(identifier);
            if (directOpt.isEmpty()) {
                logger.warn("Student login failed: user not found in hosteldb with identifier '{}'", identifier);
                throw new InvalidCredentialsException("Invalid credentials. Please verify your Register Number / Roll Number and Password.");
            }
            HostelDbReadService.HostelUserRecord rec = directOpt.get();
            if (Boolean.FALSE.equals(rec.isEnabled())) {
                logger.warn("Student login failed: account disabled for identifier '{}'", identifier);
                throw new InvalidCredentialsException("Your hostel account is currently disabled. Please contact the hostel office.");
            }
            if (!isStudentAccount(rec.role(), rec.isStudent())) {
                logger.warn("Student login failed: non-student role '{}' for identifier '{}'", rec.role(), identifier);
                throw new InvalidCredentialsException("Only student accounts can sign in here.");
            }
            if (rec.password() == null || !passwordEncoder.matches(rawPassword, rec.password())) {
                logger.warn("Student login failed: password mismatch for identifier '{}'", identifier);
                throw new InvalidCredentialsException("Invalid credentials. Please verify your Register Number / Roll Number and Password.");
            }
            return issueAuthResponseForVerifiedStudent(identifier, toHostelVerifyResDTO(rec), rec.id());
        }

        // 2. Look up student from HostelUserRepository (when sharing hosteldb)
        Optional<HostelUser> hostelUserOpt = findHostelUser(identifier);
        if (hostelUserOpt.isPresent()) {
            HostelUser hostelUser = hostelUserOpt.get();

            // Verify account is enabled and is a student account
            if (Boolean.FALSE.equals(hostelUser.getIsEnabled())) {
                logger.warn("Student login failed: account disabled for identifier '{}'", identifier);
                throw new InvalidCredentialsException("Your hostel account is currently disabled. Please contact the hostel office.");
            }
            if (!isStudentAccount(hostelUser.getRole(), hasStudentRecord(hostelUser.getId()))) {
                logger.warn("Student login failed: non-student role '{}' for identifier '{}'", hostelUser.getRole(), identifier);
                throw new InvalidCredentialsException("Only student accounts can sign in here.");
            }

            // Verify BCrypt password against hostelUser.password
            if (hostelUser.getPassword() == null || !passwordEncoder.matches(rawPassword, hostelUser.getPassword())) {
                logger.warn("Student login failed: password mismatch for identifier '{}'", identifier);
                throw new InvalidCredentialsException("Invalid credentials. Please verify your Register Number / Roll Number and Password.");
            }

            return issueAuthResponseForHostelUser(hostelUser);
        }

        // 2. Fallback: verify credentials via HostelApp API (/api/auth/verify-details) when using separate DBs
        HostelVerifyResDTO verifyRes;
        try {
            verifyRes = studentVerificationService.verifyHostelCredentials(
                    new HostelVerifyReqDTO(identifier, rawPassword)
            );
        } catch (Exception e) {
            logger.error("Hostel API verification failed for identifier '{}': {}", identifier, e.getMessage());
            throw new InvalidCredentialsException("Unable to verify hostel credentials right now. Please try again.");
        }

        if (verifyRes == null || !verifyRes.isVerified()) {
            logger.warn("Student login failed: Hostel API rejected credentials for identifier '{}'", identifier);
            throw new InvalidCredentialsException("Invalid credentials. Please verify your Register Number / Roll Number and Password.");
        }

        if (verifyRes.getName() == null || verifyRes.getDepartment() == null) {
            HostelVerifyResDTO fetched = studentVerificationService.fetchHostelStudentDetails(identifier);
            if (fetched != null) {
                verifyRes = fetched;
            }
        }

        return issueAuthResponseForVerifiedStudent(identifier, verifyRes, null);
    }

    /**
     * Authenticates a student via verified HostelApp SSO without checking password.
     */
    @Transactional
    public AuthResponseDTO loginBySsoIdentifier(String identifier) {
        if (identifier == null || identifier.trim().isEmpty()) {
            throw new InvalidCredentialsException("Invalid SSO identifier.");
        }

        String trimmed = identifier.trim();
        if (hostelDbReadService != null && hostelDbReadService.isConfigured()) {
            Optional<HostelDbReadService.HostelUserRecord> directOpt = hostelDbReadService.findByIdentifier(trimmed);
            if (directOpt.isEmpty()) {
                logger.warn("Student SSO failed: user not found in hosteldb with identifier '{}'", trimmed);
                throw new InvalidCredentialsException("Student account not found in hostel records.");
            }
            HostelDbReadService.HostelUserRecord rec = directOpt.get();
            if (Boolean.FALSE.equals(rec.isEnabled())) {
                logger.warn("Student SSO failed: account disabled for identifier '{}'", trimmed);
                throw new InvalidCredentialsException("Your hostel account is currently disabled. Please contact the hostel office.");
            }
            if (!isStudentAccount(rec.role(), rec.isStudent())) {
                logger.warn("Student SSO failed: non-student role '{}' for identifier '{}'", rec.role(), trimmed);
                throw new InvalidCredentialsException("Only student accounts can sign in here.");
            }
            return issueAuthResponseForVerifiedStudent(trimmed, toHostelVerifyResDTO(rec), rec.id());
        }

        Optional<HostelUser> hostelUserOpt = findHostelUser(trimmed);
        if (hostelUserOpt.isPresent()) {
            HostelUser hostelUser = hostelUserOpt.get();
            if (Boolean.FALSE.equals(hostelUser.getIsEnabled())) {
                logger.warn("Student SSO failed: account disabled for identifier '{}'", trimmed);
                throw new InvalidCredentialsException("Your hostel account is currently disabled. Please contact the hostel office.");
            }
            if (!isStudentAccount(hostelUser.getRole(), hasStudentRecord(hostelUser.getId()))) {
                logger.warn("Student SSO failed: non-student role '{}' for identifier '{}'", hostelUser.getRole(), trimmed);
                throw new InvalidCredentialsException("Only student accounts can sign in here.");
            }
            return issueAuthResponseForHostelUser(hostelUser);
        }

        // Separate DB mode: HostelSsoService already verified the HMAC-SHA256 signature from GCESHostel
        HostelVerifyResDTO fetched = studentVerificationService.fetchHostelStudentDetails(trimmed);
        return issueAuthResponseForVerifiedStudent(trimmed, fetched, null);
    }

    /**
     * Only accounts with a student record in GCES Hostel sign in as students. A role alone
     * does not decide it: staff accounts and the developer administrator's staff account
     * have no student record, and staff roles are refused even if one existed.
     */
    private boolean isStudentAccount(String role, boolean isStudentRow) {
        if (!isStudentRow) {
            return false;
        }
        if (role == null || role.isBlank()) {
            return true;
        }
        return !role.trim().toUpperCase().startsWith("STAFF_");
    }

    private boolean hasStudentRecord(String userId) {
        return userId != null && (hostelStudentRepository.findByUserId(userId).isPresent()
                || hostelStudentRepository.findById(userId).isPresent());
    }

    private HostelVerifyResDTO toHostelVerifyResDTO(HostelDbReadService.HostelUserRecord rec) {
        String regNo = rec.registerNumber() != null ? String.valueOf(rec.registerNumber()) : rec.id();
        String rollNo = regNo;
        return HostelVerifyResDTO.builder()
                .verified(true)
                .name(rec.name())
                .registerNo(regNo)
                .rollNo(rollNo)
                .emailId(rec.email())
                .department(rec.dept())
                .currentYear(rec.year())
                .gender(rec.gender())
                .build();
    }

    /**
     * Central account checks shared by every student sign-in path: blocks disabled accounts and
     * accounts that have not finished first-time setup, and returns the password fingerprint
     * embedded in the session. Every session is tied to the central account, so sign-in is
     * refused while the central tables cannot be read.
     */
    private String centralFingerprint(String userId) {
        if (!centralIdentityService.isAvailable()) {
            throw new InvalidCredentialsException("Hostel accounts cannot be checked right now. Please try again in a few minutes.");
        }
        if (userId == null) throw new InvalidCredentialsException("Student account not found in hostel records.");
        CentralIdentityService.CentralUser user = centralIdentityService.findById(userId)
                .orElseThrow(() -> new InvalidCredentialsException("Student account not found in hostel records."));
        String block = CentralIdentityService.accountBlockReason(user);
        if (block != null) {
            throw new InvalidCredentialsException(block);
        }
        return CentralIdentityService.fingerprint(user.passwordHash());
    }

    private String issueToken(StudentDetails student, String userId) {
        return jwtUtil.generateToken(student.getRegisterNo(), student.getStudentId(), userId, centralFingerprint(userId));
    }

    private AuthResponseDTO issueAuthResponseForVerifiedStudent(String identifier, HostelVerifyResDTO verifyRes, String userId) {
        centralFingerprint(userId); // reject blocked accounts before creating or updating records
        String regNo = (verifyRes != null && verifyRes.getRegisterNo() != null && !verifyRes.getRegisterNo().isBlank())
                ? verifyRes.getRegisterNo().trim()
                : identifier;
        String rollNo = (verifyRes != null && verifyRes.getRollNo() != null && !verifyRes.getRollNo().isBlank())
                ? verifyRes.getRollNo().trim()
                : regNo;

        Optional<StudentDetails> existingStudentOpt = studentDetailsRepo.findByRegisterNo(regNo)
                .or(() -> studentDetailsRepo.findByRollNo(rollNo))
                .or(() -> studentDetailsRepo.findByRollNo(regNo))
                .or(() -> studentDetailsRepo.findByRegisterNo(rollNo))
                .or(() -> studentDetailsRepo.findByRegisterNo(identifier))
                .or(() -> studentDetailsRepo.findByRollNo(identifier));

        StudentDetails student;
        boolean onboardingRequired;

        if (existingStudentOpt.isPresent()) {
            student = existingStudentOpt.get();
            boolean updated = false;
            if (verifyRes != null) {
                // GCESHostel is the source of truth for identity fields: keep them in step.
                if (verifyRes.getName() != null && !verifyRes.getName().isBlank()
                        && !verifyRes.getName().trim().equals(student.getName())) {
                    student.setName(verifyRes.getName().trim());
                    updated = true;
                }
                if (verifyRes.getDepartment() != null && !verifyRes.getDepartment().isBlank()
                        && !verifyRes.getDepartment().trim().equals(student.getDepartment())) {
                    student.setDepartment(verifyRes.getDepartment().trim());
                    updated = true;
                }
                if (verifyRes.getGender() != null) {
                    try {
                        Gender g = Gender.valueOf(verifyRes.getGender().trim().toUpperCase());
                        if (g != student.getGender()) {
                            student.setGender(g);
                            updated = true;
                        }
                    } catch (Exception ignored) {
                    }
                }
                if (verifyRes.getCurrentYear() != null && !verifyRes.getCurrentYear().equals(student.getCurrentYear())) {
                    student.setCurrentYear(verifyRes.getCurrentYear());
                    updated = true;
                }
                if (verifyRes.getEmailId() != null && !verifyRes.getEmailId().isBlank()
                        && (student.getEmailId() == null || student.getEmailId().endsWith("@hostel.local"))) {
                    student.setEmailId(verifyRes.getEmailId().trim());
                    updated = true;
                }
                if (updated) {
                    student = studentDetailsRepo.save(student);
                }
            }
            onboardingRequired = student.getPhoneNo() == null
                    || student.getPhoneNo().trim().isEmpty();
        } else {
            onboardingRequired = true;
            student = new StudentDetails();
            student.setName((verifyRes != null && verifyRes.getName() != null && !verifyRes.getName().isBlank())
                    ? verifyRes.getName().trim()
                    : "Student");
            student.setRegisterNo(regNo);
            student.setRollNo(rollNo);
            student.setEmailId((verifyRes != null && verifyRes.getEmailId() != null && !verifyRes.getEmailId().isBlank())
                    ? verifyRes.getEmailId().trim()
                    : regNo + "@hostel.local");
            student.setDepartment((verifyRes != null && verifyRes.getDepartment() != null && !verifyRes.getDepartment().isBlank())
                    ? verifyRes.getDepartment().trim()
                    : "GENERAL");
            if (verifyRes != null && verifyRes.getCurrentYear() != null) {
                student.setCurrentYear(verifyRes.getCurrentYear());
            }
            if (verifyRes != null && verifyRes.getGender() != null) {
                try {
                    student.setGender(Gender.valueOf(verifyRes.getGender().trim().toUpperCase()));
                } catch (Exception ignored) {
                }
            }
            student = studentDetailsRepo.save(student);
        }

        String token = issueToken(student, userId);

        AuthResponseDTO response = new AuthResponseDTO();
        response.setToken(token);
        response.setStudentId(student.getStudentId());
        response.setName(student.getName());
        response.setRegisterNo(student.getRegisterNo());
        response.setRollNo(student.getRollNo());
        response.setOnboardingRequired(onboardingRequired);
        return response;
    }

    private AuthResponseDTO issueAuthResponseForHostelUser(HostelUser hostelUser) {
        centralFingerprint(hostelUser.getId()); // reject blocked accounts before creating records
        // Resolve registerNo and rollNo
        String regNo = hostelUser.getRollNumber() != null ? String.valueOf(hostelUser.getRollNumber()) : hostelUser.getId();
        String rollNo = regNo;

        // Check if student exists in mr_student_details
        Optional<StudentDetails> existingStudentOpt = studentDetailsRepo.findByRegisterNo(regNo)
                .or(() -> studentDetailsRepo.findByRollNo(rollNo))
                .or(() -> studentDetailsRepo.findByRollNo(regNo))
                .or(() -> studentDetailsRepo.findByRegisterNo(rollNo));

        StudentDetails student;
        boolean onboardingRequired;

        if (existingStudentOpt.isPresent()) {
            student = existingStudentOpt.get();
            if (student.getPhoneNo() != null && !student.getPhoneNo().trim().isEmpty()) {
                onboardingRequired = false;
            } else {
                onboardingRequired = true;
            }
        } else {
            // Upsert / populate initial record from HostelUser and HostelStudent
            onboardingRequired = true;
            student = new StudentDetails();
            student.setName(hostelUser.getName() != null ? hostelUser.getName() : "Student");
            student.setRegisterNo(regNo);
            student.setRollNo(rollNo);
            student.setEmailId((hostelUser.getEmail() != null && !hostelUser.getEmail().trim().isEmpty())
                    ? hostelUser.getEmail().trim()
                    : regNo + "@hostel.local");

            // Look up corresponding student details from HostelStudent
            Optional<HostelStudent> hostelStudentOpt = hostelStudentRepository.findByUserId(hostelUser.getId())
                    .or(() -> hostelStudentRepository.findById(hostelUser.getId()));

            if (hostelStudentOpt.isPresent()) {
                HostelStudent hs = hostelStudentOpt.get();
                student.setDepartment(hs.getDept() != null ? hs.getDept() : "GENERAL");
                student.setCurrentYear(hs.getYear());
                if (hs.getGender() != null) {
                    try {
                        student.setGender(Gender.valueOf(hs.getGender().toUpperCase()));
                    } catch (Exception e) {
                        logger.debug("Could not map gender '{}' directly to enum", hs.getGender());
                    }
                }
            } else {
                student.setDepartment("GENERAL");
            }

            student = studentDetailsRepo.save(student);
        }

        // Generate JWT token using student's register number as the subject
        String token = issueToken(student, hostelUser.getId());

        AuthResponseDTO response = new AuthResponseDTO();
        response.setToken(token);
        response.setStudentId(student.getStudentId());
        response.setName(student.getName());
        response.setRegisterNo(student.getRegisterNo());
        response.setRollNo(student.getRollNo());
        response.setOnboardingRequired(onboardingRequired);

        return response;
    }

    private Optional<HostelUser> findHostelUser(String identifier) {
        // Try parsing identifier as Long (register_number)
        try {
            Long rollNumber = Long.parseLong(identifier);
            Optional<HostelUser> userByRoll = hostelUserRepository.findByRollNumber(rollNumber);
            if (userByRoll.isPresent()) {
                return userByRoll;
            }
        } catch (NumberFormatException ignored) {
            // Not a numeric Long
        }

        // Try lookup by user ID (e.g. roll number string like 21CS001, case-insensitive)
        Optional<HostelUser> userById = hostelUserRepository.findById(identifier)
                .or(() -> hostelUserRepository.findByIdIgnoreCase(identifier));
        if (userById.isPresent()) {
            return userById;
        }

        // Try lookup by email if identifier contains '@'
        if (identifier.contains("@")) {
            return hostelUserRepository.findByEmail(identifier)
                    .or(() -> hostelUserRepository.findByEmailIgnoreCase(identifier));
        }

        return Optional.empty();
    }

    @Transactional
    public void completeProfile(Long studentId, String username, CompleteProfileReqDTO req) {
        StudentDetails student = null;
        if (studentId != null) {
            student = studentDetailsRepo.findById(studentId).orElse(null);
        }
        if (student == null && username != null) {
            student = studentDetailsRepo.findByRegisterNo(username)
                    .or(() -> studentDetailsRepo.findByRollNo(username))
                    .orElse(null);
        }

        if (student == null) {
            throw new InvalidCredentialsException("Student record not found. Please log in again.");
        }

        if (req.getRollNo() != null && !req.getRollNo().isBlank()) {
            String cleanRollNo = req.getRollNo().trim().toUpperCase();
            Long currentStudentId = student.getStudentId();
            studentDetailsRepo.findByRollNo(cleanRollNo)
                    .filter(existing -> !existing.getStudentId().equals(currentStudentId))
                    .ifPresent(existing -> {
                        throw new IllegalArgumentException("Roll number is already registered to another student.");
                    });
            student.setRollNo(cleanRollNo);
        }

        student.setPhoneNo(req.getPhoneNo().trim());
        studentDetailsRepo.save(student);
        logger.info("Student profile completed for registerNo: {}, studentId: {}", student.getRegisterNo(), student.getStudentId());
    }
}
