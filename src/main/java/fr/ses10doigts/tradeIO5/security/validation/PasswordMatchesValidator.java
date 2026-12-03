package fr.ses10doigts.tradeIO5.security.validation;

import fr.ses10doigts.tradeIO5.security.model.payload.request.SignupRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class PasswordMatchesValidator
implements ConstraintValidator<PasswordMatches, Object> {

    @Override
    public void initialize(PasswordMatches constraintAnnotation) {
        ConstraintValidator.super.initialize(constraintAnnotation);
    }

    @Override
    public boolean isValid(Object obj, ConstraintValidatorContext context){
	SignupRequest user = (SignupRequest) obj;
	boolean ok = user.getPassword().equals(user.getVerifPassword());
	if( ok ) {
	    log.info("Passwords match");
	} else {
        log.info("Passwords not matching : {} <> {}", user.getPassword(), user.getVerifPassword());
	}

	return ok;
    }
}