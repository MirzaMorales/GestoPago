package com.proyecto.servicios.model.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Correo que se quiere registrar; viaja en el cuerpo, no en la URL. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CorreoRequest {

    @NotBlank(message = "El correo electrónico es obligatorio")
    @Email(message = "El formato del correo electrónico es inválido")
    @Size(max = 100, message = "El correo electrónico no puede exceder 100 caracteres")
    @Pattern(regexp = PatronesSeguros.CORREO, message = PatronesSeguros.MENSAJE_CORREO)
    private String correo;
}
