package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.*;
import com.proyecto.servicios.exception.*;
import com.proyecto.servicios.mapper.ClienteMapper;
import com.proyecto.servicios.model.request.ActualizaClienteRequest;
import com.proyecto.servicios.model.request.BuscaClienteRequest;
import com.proyecto.servicios.model.request.RegistroClienteRequest;
import com.proyecto.servicios.model.response.ClienteResponse;
import com.proyecto.servicios.repositorys.*;
import com.proyecto.servicios.service.CatalogoDomicilioService;
import com.proyecto.servicios.service.CatalogoOcupacionService;
import com.proyecto.servicios.service.ValidadorIdentidad;
import com.proyecto.servicios.service.ClienteService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Period;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

@Service
public class ClienteServiceImpl implements ClienteService {

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private DomicilioRepository domicilioRepository;

    @Autowired
    private CuentaRepository cuentaRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteMapper clienteMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CatalogoDomicilioService catalogoDomicilio;

    @Autowired
    private CatalogoOcupacionService catalogoOcupacion;

    /** Versión vigente de los Términos y Condiciones y del Aviso de Privacidad (la app la muestra y la envía). */
    @Value("${app.legal.version:2026-11-10}")
    private String versionTerminosVigente = "2026-11-10";

    @Override
    @Transactional
    public ClienteResponse registrarCliente(RegistroClienteRequest request) {
        // 1. Validar mayoría de edad (18+ años)
        if (request.getFechaNacimiento() == null) {
            throw new ValidacionNegocioException("La fecha de nacimiento es obligatoria");
        }
        int edad = Period.between(request.getFechaNacimiento(), LocalDate.now()).getYears();
        if (edad < 18) {
            throw new ValidacionNegocioException("El cliente debe ser mayor de edad (18 años o más)");
        }
        if (edad > 120) {
            throw new ValidacionNegocioException("La fecha de nacimiento no es válida");
        }

        // 1.0 CURP y RFC coherentes con la fecha de nacimiento y el sexo; ocupación del catálogo
        String errorIdentidad = ValidadorIdentidad.errorCurp(request.getCurp(), request.getFechaNacimiento(), request.getSexo());
        if (errorIdentidad == null) {
            errorIdentidad = ValidadorIdentidad.errorRfc(request.getRfc().trim().toUpperCase(), request.getFechaNacimiento());
        }
        if (errorIdentidad != null) {
            throw new ValidacionNegocioException(errorIdentidad);
        }
        catalogoOcupacion.validar(request.getOcupacion());

        // 1.1 El domicilio debe existir en el catálogo nacional de códigos postales (SEPOMEX)
        catalogoDomicilio.validar(request.getDomicilio());

        // 1.2 Consentimiento de la versión VIGENTE de Términos y Aviso de Privacidad
        if (!Boolean.TRUE.equals(request.getAceptaTerminos())) {
            throw new ValidacionNegocioException("Debes aceptar los Términos y Condiciones y el Aviso de Privacidad");
        }
        if (!versionTerminosVigente.equals(request.getVersionTerminos())) {
            throw new ValidacionNegocioException(
                    "Los Términos y el Aviso de Privacidad se actualizaron; revísalos y acéptalos de nuevo");
        }

        // 2. Validar unicidad de CURP, RFC y Correo
        String curp = request.getCurp().trim().toUpperCase();
        if (clienteRepository.existsByCurp(curp)) {
            throw new CurpDuplicadaException("Ya existe un cliente registrado con la CURP: " + curp);
        }

        String rfc = request.getRfc().trim().toUpperCase();
        if (clienteRepository.existsByRfc(rfc)) {
            throw new RfcDuplicadoException("Ya existe un cliente registrado con el RFC: " + rfc);
        }

        String correo = normalizar(request.getCorreo());
        if (correoEnUso(correo)) {
            throw new CorreoDuplicadoException("Ya existe un registro asociado al correo electrónico: " + correo);
        }

        // 3. Crear Domicilio
        Domicilio domicilio = clienteMapper.toDomicilioEntity(request.getDomicilio());
        Domicilio domicilioGuardado = domicilioRepository.save(domicilio);

        // 4. Crear Cliente
        Cliente cliente = clienteMapper.toClienteEntity(request, domicilioGuardado);
        // Constancia del consentimiento (Términos y Aviso de Privacidad), ya verificado contra la versión vigente
        cliente.setTerminosVersion(versionTerminosVigente);
        cliente.setTerminosAceptadosEn(OffsetDateTime.now());
        Cliente clienteGuardado = clienteRepository.save(cliente);

        // 5. Crear Cuenta Bancaria Única
        String numeroCuenta = generarNumeroCuentaUnico();
        Cuenta cuenta = Cuenta.builder()
                .numeroCuenta(numeroCuenta)
                .cliente(clienteGuardado)
                .saldo(BigDecimal.ZERO)
                .estatus(EstatusCuenta.ACTIVA)
                .build();
        cuentaRepository.save(cuenta);

        // 6. Crear Usuario de Acceso cifrado con BCrypt
        String passwordCifrada = passwordEncoder.encode(request.getPassword());
        Usuario usuario = Usuario.builder()
                .cliente(clienteGuardado)
                .correo(correo)
                .password(passwordCifrada)
                .activo(true)
                .build();
        usuarioRepository.save(usuario);

        // Refrescar cliente completo con sus relaciones
        Cliente clienteCompleto = clienteRepository.findById(clienteGuardado.getId())
                .orElse(clienteGuardado);

        return clienteMapper.toClienteResponse(clienteCompleto);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean correoDisponible(String correo) {
        return !correoEnUso(normalizar(correo));
    }

    private static String normalizar(String correo) {
        return correo.trim().toLowerCase();
    }

    /** Un correo identifica una sola cuenta: se revisa en clientes y en usuarios (incluye administradores). */
    private boolean correoEnUso(String correo) {
        return clienteRepository.existsByCorreo(correo) || usuarioRepository.existsByCorreo(correo);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> buscarClientesDinamico(BuscaClienteRequest c) {
        List<Cliente> clientes = clienteRepository.findAll(
                ClienteSpecification.buscarConFiltros(c.getId(), c.getCurp(), c.getRfc(), c.getCorreo(), c.getNombre(),
                        c.getApellido(), c.getActivo(), c.getFechaInicio(), c.getFechaFin(), c.getNumeroCuenta())
        );
        if (clientes.isEmpty() && c.getId() != null) {
            throw new ClienteNoEncontradoException("No se encontró el cliente con ID: " + c.getId());
        }
        // Si ningún cliente coincide con los filtros, se regresan todos
        if (clientes.isEmpty()) {
            clientes = clienteRepository.findAll();
        }
        return clientes.stream().map(clienteMapper::toClienteResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ClienteResponse actualizarCliente(ActualizaClienteRequest request) {
        Cliente cliente = clienteRepository.findById(request.getId())
                .orElseThrow(() -> new ClienteNoEncontradoException("No se encontró el cliente con ID: " + request.getId()));

        // Validar mayoría de edad
        if (Period.between(request.getFechaNacimiento(), LocalDate.now()).getYears() < 18) {
            throw new ValidacionNegocioException("El cliente debe ser mayor de edad (18 años o más)");
        }
        catalogoOcupacion.validar(request.getOcupacion());

        // Si el correo cambió, verificar que no esté usado por otro cliente/usuario
        String nuevoCorreo = normalizar(request.getCorreo());
        if (!cliente.getCorreo().equalsIgnoreCase(nuevoCorreo)) {
            if (correoEnUso(nuevoCorreo)) {
                throw new CorreoDuplicadoException("El correo " + nuevoCorreo + " ya está en uso por otro registro");
            }
            cliente.setCorreo(nuevoCorreo);
            if (cliente.getUsuario() != null) {
                cliente.getUsuario().setCorreo(nuevoCorreo);
            }
        }

        cliente.setNombre(request.getNombre().trim());
        cliente.setSegundoNombre(request.getSegundoNombre() != null ? request.getSegundoNombre().trim() : null);
        cliente.setApellidoPaterno(request.getApellidoPaterno().trim());
        cliente.setApellidoMaterno(request.getApellidoMaterno().trim());
        cliente.setFechaNacimiento(request.getFechaNacimiento());
        cliente.setSexo(request.getSexo().trim());
        cliente.setNacionalidad(request.getNacionalidad() != null && !request.getNacionalidad().isBlank() ? request.getNacionalidad().trim() : "Mexicana");
        cliente.setEstadoCivil(request.getEstadoCivil().trim());
        cliente.setTelefonoMovil(request.getTelefonoMovil().trim());
        cliente.setTelefonoAlternativo(request.getTelefonoAlternativo() != null ? request.getTelefonoAlternativo().trim() : null);
        cliente.setOcupacion(request.getOcupacion().trim());
        cliente.setEmpresa(request.getEmpresa().trim());
        cliente.setIngresoMensual(request.getIngresoMensual());

        // Actualizar Domicilio (validado contra el catálogo SEPOMEX)
        Domicilio dom = cliente.getDomicilio();
        if (dom != null && request.getDomicilio() != null) {
            catalogoDomicilio.validar(request.getDomicilio());
            dom.setCalle(request.getDomicilio().getCalle().trim());
            dom.setNumeroExterior(request.getDomicilio().getNumeroExterior().trim());
            dom.setNumeroInterior(request.getDomicilio().getNumeroInterior() != null ? request.getDomicilio().getNumeroInterior().trim() : null);
            dom.setColonia(request.getDomicilio().getColonia().trim());
            dom.setMunicipio(request.getDomicilio().getMunicipio().trim());
            dom.setEstado(request.getDomicilio().getEstado().trim());
            dom.setCodigoPostal(request.getDomicilio().getCodigoPostal().trim());
            if (request.getDomicilio().getPais() != null && !request.getDomicilio().getPais().isBlank()) {
                dom.setPais(request.getDomicilio().getPais().trim());
            }
        }

        Cliente clienteActualizado = clienteRepository.save(cliente);
        return clienteMapper.toClienteResponse(clienteActualizado);
    }

    @Override
    @Transactional
    public void darDeBajaLogicaCliente(Long id) {
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ClienteNoEncontradoException("No se encontró el cliente con ID: " + id));

        cliente.setActivo(false);
        clienteRepository.save(cliente);

        if (cliente.getUsuario() != null) {
            cliente.getUsuario().setActivo(false);
            usuarioRepository.save(cliente.getUsuario());
        }

        cuentaRepository.findByClienteId(id).stream()
                .filter(cuenta -> cuenta.getEstatus() == EstatusCuenta.ACTIVA)
                .forEach(cuenta -> cuenta.setEstatus(EstatusCuenta.INACTIVA));
    }

    private String generarNumeroCuentaUnico() {
        Random random = new Random();
        String numeroCuenta;
        do {
            long sufijo = 100000000000L + (long) (random.nextDouble() * 899999999999L);
            numeroCuenta = "4001" + sufijo;
        } while (cuentaRepository.existsByNumeroCuenta(numeroCuenta));
        return numeroCuenta;
    }
}
