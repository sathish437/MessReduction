package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.InvalidCredentialsException;
import com.hostel.MessReduction.DTO.ReqDTO.StudentLoginReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.AuthResponseDTO;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.Entity.readonly.HostelStudent;
import com.hostel.MessReduction.Entity.readonly.HostelUser;
import com.hostel.MessReduction.Repo.HostelStudentRepository;
import com.hostel.MessReduction.Repo.HostelUserRepository;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
import com.hostel.MessReduction.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class StudentAuthServiceTest {

    @Mock
    private StudentDetailsRepo studentDetailsRepo;

    @Mock
    private HostelUserRepository hostelUserRepository;

    @Mock
    private HostelStudentRepository hostelStudentRepository;

    @Mock
    private HostelDbReadService hostelDbReadService;

    @Mock
    private StudentVerificationService studentVerificationService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtUtil jwtUtil;

    /** Not reachable in these tests (default mock): the API/JPA paths without central session claims. */
    @Mock
    private CentralIdentityService centralIdentityService;

    @InjectMocks
    private StudentAuthService studentAuthService;

    private StudentLoginReqDTO reqDto;
    private StudentDetails student;
    private HostelUser hostelUser;

    @BeforeEach
    void setUp() {
        reqDto = new StudentLoginReqDTO();
        reqDto.setIdentifier("730421104001");
        reqDto.setPassword("hostelPassword");

        hostelUser = new HostelUser();
        // Since HostelUser has private fields without setters, we can use reflection or test data
        try {
            java.lang.reflect.Field idField = HostelUser.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(hostelUser, "21CS001");

            java.lang.reflect.Field rollField = HostelUser.class.getDeclaredField("rollNumber");
            rollField.setAccessible(true);
            rollField.set(hostelUser, 730421104001L);

            java.lang.reflect.Field nameField = HostelUser.class.getDeclaredField("name");
            nameField.setAccessible(true);
            nameField.set(hostelUser, "Alice");

            java.lang.reflect.Field pwField = HostelUser.class.getDeclaredField("password");
            pwField.setAccessible(true);
            pwField.set(hostelUser, "$2a$10$hashedPassword");

            java.lang.reflect.Field emailField = HostelUser.class.getDeclaredField("email");
            emailField.setAccessible(true);
            emailField.set(hostelUser, "alice@gces.edu.in");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        // The account has a student record in GCES Hostel (staff accounts have none).
        lenient().when(hostelStudentRepository.findByUserId("21CS001"))
                .thenReturn(Optional.of(new com.hostel.MessReduction.Entity.readonly.HostelStudent()));

        student = new StudentDetails();
        student.setStudentId(1L);
        student.setName("Alice");
        student.setRegisterNo("730421104001");
        student.setRollNo("21CS001");
        student.setDob(LocalDate.of(2004, 5, 18));
        student.setPhoneNo("9876543210");

        lenient().when(studentDetailsRepo.save(any(StudentDetails.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void testLogin_SuccessExistingStudent_NoOnboarding() {
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));
        when(passwordEncoder.matches("hostelPassword", "$2a$10$hashedPassword")).thenReturn(true);
        when(studentDetailsRepo.findByRegisterNo("730421104001")).thenReturn(Optional.of(student));
        centralAccountReachable();
        when(jwtUtil.generateToken("730421104001", 1L, "21CS001", CentralIdentityService.fingerprint("$2a$10$hashedPassword"))).thenReturn("mock-jwt-token");

        AuthResponseDTO result = studentAuthService.login(reqDto);

        assertNotNull(result);
        assertEquals("mock-jwt-token", result.getToken());
        assertEquals(1L, result.getStudentId());
        assertEquals("Alice", result.getName());
        assertEquals("730421104001", result.getRegisterNo());
        assertEquals("21CS001", result.getRollNo());
        assertFalse(result.getOnboardingRequired());

        verify(hostelUserRepository, times(1)).findByRollNumber(730421104001L);
        verify(passwordEncoder, times(1)).matches("hostelPassword", "$2a$10$hashedPassword");
        verify(jwtUtil, times(1)).generateToken("730421104001", 1L, "21CS001", CentralIdentityService.fingerprint("$2a$10$hashedPassword"));
    }

    @Test
    void testLogin_SuccessNewStudent_NoOnboarding() {
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));
        when(passwordEncoder.matches("hostelPassword", "$2a$10$hashedPassword")).thenReturn(true);
        when(studentDetailsRepo.findByRegisterNo("730421104001")).thenReturn(Optional.empty());
        when(studentDetailsRepo.findByRollNo(anyString())).thenReturn(Optional.empty());

        StudentDetails savedStudent = new StudentDetails();
        savedStudent.setStudentId(2L);
        savedStudent.setName("Alice");
        savedStudent.setRegisterNo("730421104001");
        savedStudent.setRollNo("21CS001");
        when(studentDetailsRepo.save(any(StudentDetails.class))).thenReturn(savedStudent);
        centralAccountReachable();
        when(jwtUtil.generateToken("730421104001", 2L, "21CS001", CentralIdentityService.fingerprint("$2a$10$hashedPassword"))).thenReturn("mock-jwt-token-new");

        AuthResponseDTO result = studentAuthService.login(reqDto);

        assertNotNull(result);
        assertEquals("mock-jwt-token-new", result.getToken());
        assertEquals(2L, result.getStudentId());
        // Never asks for a mobile or roll number, even for a student new to Mess Reduction.
        assertFalse(result.getOnboardingRequired());

        verify(studentDetailsRepo, times(1)).save(any(StudentDetails.class));
    }

    /** The central GCES Hostel account of the test student, readable and in good standing. */
    private void centralAccountReachable() {
        when(centralIdentityService.isAvailable()).thenReturn(true);
        when(centralIdentityService.findById("21CS001")).thenReturn(Optional.of(new CentralIdentityService.CentralUser(
                "21CS001", "Alice", 730421104001L, "alice@gces.edu.in", "$2a$10$hashedPassword", "STUDENT",
                true, null, null, true, true, false, "CSE", 3, "FEMALE")));
    }

    @Test
    void testLogin_RefusedWhileCentralAccountsUnreadable() {
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));
        when(passwordEncoder.matches("hostelPassword", "$2a$10$hashedPassword")).thenReturn(true);
        when(centralIdentityService.isAvailable()).thenReturn(false);

        InvalidCredentialsException exception = assertThrows(
                InvalidCredentialsException.class,
                () -> studentAuthService.login(reqDto)
        );

        assertTrue(exception.getMessage().contains("cannot be checked right now"));
        verifyNoInteractions(jwtUtil);
        verify(studentDetailsRepo, never()).save(any(StudentDetails.class));
    }

    @Test
    void testLogin_RefusedWhenCentralAccountDisabled() {
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));
        when(passwordEncoder.matches("hostelPassword", "$2a$10$hashedPassword")).thenReturn(true);
        when(centralIdentityService.isAvailable()).thenReturn(true);
        when(centralIdentityService.findById("21CS001")).thenReturn(Optional.of(new CentralIdentityService.CentralUser(
                "21CS001", "Alice", 730421104001L, "alice@gces.edu.in", "$2a$10$hashedPassword", "STUDENT",
                false, null, null, true, true, false, "CSE", 3, "FEMALE")));

        assertThrows(InvalidCredentialsException.class, () -> studentAuthService.login(reqDto));
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void testLogin_UserNotFoundInHostelDb() {
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.empty());
        when(hostelUserRepository.findById("730421104001")).thenReturn(Optional.empty());

        InvalidCredentialsException exception = assertThrows(
                InvalidCredentialsException.class,
                () -> studentAuthService.login(reqDto)
        );

        assertTrue(exception.getMessage().contains("Invalid credentials"));
        verifyNoInteractions(passwordEncoder);
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void testLogin_PasswordMismatch() {
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));
        when(passwordEncoder.matches("hostelPassword", "$2a$10$hashedPassword")).thenReturn(false);

        InvalidCredentialsException exception = assertThrows(
                InvalidCredentialsException.class,
                () -> studentAuthService.login(reqDto)
        );

        assertTrue(exception.getMessage().contains("Invalid credentials"));
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void testLoginBySsoIdentifier_Success() {
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));
        when(studentDetailsRepo.findByRegisterNo("730421104001")).thenReturn(Optional.of(student));
        centralAccountReachable();
        when(jwtUtil.generateToken("730421104001", 1L, "21CS001", CentralIdentityService.fingerprint("$2a$10$hashedPassword"))).thenReturn("sso-jwt-token");

        AuthResponseDTO result = studentAuthService.loginBySsoIdentifier("730421104001");

        assertNotNull(result);
        assertEquals("sso-jwt-token", result.getToken());
        assertEquals("730421104001", result.getRegisterNo());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void testLoginBySsoIdentifier_DisabledAccount() throws Exception {
        java.lang.reflect.Field enabledField = HostelUser.class.getDeclaredField("isEnabled");
        enabledField.setAccessible(true);
        enabledField.set(hostelUser, false);

        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));

        InvalidCredentialsException ex = assertThrows(
                InvalidCredentialsException.class,
                () -> studentAuthService.loginBySsoIdentifier("730421104001")
        );
        assertTrue(ex.getMessage().contains("disabled"));
    }

    @Test
    void testLogin_RefusedWithoutStudentRecord() {
        when(hostelStudentRepository.findByUserId("21CS001")).thenReturn(Optional.empty());
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));

        InvalidCredentialsException ex = assertThrows(
                InvalidCredentialsException.class,
                () -> studentAuthService.login(reqDto)
        );
        assertTrue(ex.getMessage().contains("Only student accounts"));
        verifyNoInteractions(passwordEncoder);
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void testSso_RefusedWithoutStudentRecord() {
        when(hostelStudentRepository.findByUserId("21CS001")).thenReturn(Optional.empty());
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));

        assertThrows(InvalidCredentialsException.class,
                () -> studentAuthService.loginBySsoIdentifier("730421104001"));
        verifyNoInteractions(jwtUtil);
    }

    // ── Mobile number and register number come from the central profile ──

    private HostelDbReadService.HostelUserRecord centralRecord(String phone) {
        return new HostelDbReadService.HostelUserRecord("21CS001", "Alice", 730421104001L, "alice@gces.edu.in",
                "$2a$10$hashedPassword", "STUDENT", true, true, "CSE", 3, "FEMALE", phone);
    }

    private void directHostelDb(String phone) {
        when(hostelDbReadService.isConfigured()).thenReturn(true);
        when(hostelDbReadService.findByIdentifier("730421104001")).thenReturn(Optional.of(centralRecord(phone)));
        centralAccountReachable();
        when(jwtUtil.generateToken(anyString(), anyLong(), anyString(), anyString())).thenReturn("jwt");
    }

    @Test
    void normalisesIndianMobileNumbers() {
        assertEquals("9876543210", StudentAuthService.normaliseIndianMobile("9876543210"));
        assertEquals("9876543210", StudentAuthService.normaliseIndianMobile("+91 98765 43210"));
        assertEquals("9876543210", StudentAuthService.normaliseIndianMobile("919876543210"));
        assertEquals("9876543210", StudentAuthService.normaliseIndianMobile("09876543210"));
        assertEquals("9876543210", StudentAuthService.normaliseIndianMobile("98765-43210"));
        assertNull(StudentAuthService.normaliseIndianMobile("12345"));
        assertNull(StudentAuthService.normaliseIndianMobile("1234567890")); // not a mobile (starts with 1)
        assertNull(StudentAuthService.normaliseIndianMobile("4498765432101"));
        assertNull(StudentAuthService.normaliseIndianMobile(null));
    }

    @Test
    void signInCopiesTheCentralMobileNumber_NoPrompt() {
        student.setPhoneNo(null);
        directHostelDb("+91 98765 43210");
        when(studentDetailsRepo.findByRegisterNo("730421104001")).thenReturn(Optional.of(student));
        when(studentDetailsRepo.existsByPhoneNoAndStudentIdNot("9876543210", 1L)).thenReturn(false);

        AuthResponseDTO result = studentAuthService.loginBySsoIdentifier("730421104001");

        assertFalse(result.getOnboardingRequired());
        assertEquals("9876543210", student.getPhoneNo());
        verify(studentDetailsRepo).save(student);
    }

    @Test
    void signInUpdatesAChangedCentralMobileNumber() {
        directHostelDb("9123456780");
        when(studentDetailsRepo.findByRegisterNo("730421104001")).thenReturn(Optional.of(student));
        when(studentDetailsRepo.existsByPhoneNoAndStudentIdNot("9123456780", 1L)).thenReturn(false);

        studentAuthService.loginBySsoIdentifier("730421104001");

        assertEquals("9123456780", student.getPhoneNo());
    }

    @Test
    void mobileHeldByAnotherStudentIsNotCopied_SignInStillSucceeds() {
        student.setPhoneNo(null);
        directHostelDb("9876543210");
        when(studentDetailsRepo.findByRegisterNo("730421104001")).thenReturn(Optional.of(student));
        when(studentDetailsRepo.existsByPhoneNoAndStudentIdNot("9876543210", 1L)).thenReturn(true);

        AuthResponseDTO result = studentAuthService.loginBySsoIdentifier("730421104001");

        assertEquals("jwt", result.getToken());
        assertFalse(result.getOnboardingRequired());
        assertNull(student.getPhoneNo());
    }

    @Test
    void invalidOrMissingCentralMobileDoesNotBlockSignIn() {
        student.setPhoneNo(null);
        directHostelDb("12345");
        when(studentDetailsRepo.findByRegisterNo("730421104001")).thenReturn(Optional.of(student));

        AuthResponseDTO result = studentAuthService.loginBySsoIdentifier("730421104001");

        assertFalse(result.getOnboardingRequired());
        assertNull(student.getPhoneNo());
        verify(studentDetailsRepo, never()).existsByPhoneNoAndStudentIdNot(anyString(), anyLong());
    }

    @Test
    void newStudentGetsTheCentralMobileAndRegisterNumber() {
        directHostelDb("9876543210");
        when(studentDetailsRepo.findByRegisterNo(anyString())).thenReturn(Optional.empty());
        when(studentDetailsRepo.findByRollNo(anyString())).thenReturn(Optional.empty());
        when(studentDetailsRepo.existsByPhoneNo("9876543210")).thenReturn(false);
        when(studentDetailsRepo.save(any(StudentDetails.class))).thenAnswer(inv -> {
            StudentDetails s = inv.getArgument(0);
            s.setStudentId(5L);
            return s;
        });

        AuthResponseDTO result = studentAuthService.loginBySsoIdentifier("730421104001");

        assertFalse(result.getOnboardingRequired());
        org.mockito.ArgumentCaptor<StudentDetails> saved = org.mockito.ArgumentCaptor.forClass(StudentDetails.class);
        verify(studentDetailsRepo).save(saved.capture());
        assertEquals("9876543210", saved.getValue().getPhoneNo());
        assertEquals("730421104001", saved.getValue().getRegisterNo());
        assertEquals("730421104001", saved.getValue().getRollNo());
    }

    @Test
    void jpaPathAlsoCopiesTheCentralMobileNumber() throws Exception {
        HostelStudent hs = new HostelStudent();
        java.lang.reflect.Field phone = HostelStudent.class.getDeclaredField("phoneNumber");
        phone.setAccessible(true);
        phone.set(hs, "+919876543210");
        when(hostelStudentRepository.findByUserId("21CS001")).thenReturn(Optional.of(hs));
        when(hostelUserRepository.findByRollNumber(730421104001L)).thenReturn(Optional.of(hostelUser));
        student.setPhoneNo(null);
        when(studentDetailsRepo.findByRegisterNo("730421104001")).thenReturn(Optional.of(student));
        when(studentDetailsRepo.existsByPhoneNoAndStudentIdNot("9876543210", 1L)).thenReturn(false);
        centralAccountReachable();
        when(jwtUtil.generateToken(anyString(), anyLong(), anyString(), anyString())).thenReturn("jwt");

        AuthResponseDTO result = studentAuthService.loginBySsoIdentifier("730421104001");

        assertFalse(result.getOnboardingRequired());
        assertEquals("9876543210", student.getPhoneNo());
        // A roll number Mess Reduction already holds is kept: the central tables have none.
        assertEquals("21CS001", student.getRollNo());
    }
}
