export 'models_admin.dart';
import 'dart:math';

import 'api_client.dart';
import 'models.dart';
import 'models_admin.dart';

/// Endpoints del backend usados por la app (web y móvil comparten exactamente los mismos).
class GestoPagoApi {
  GestoPagoApi(this.client);

  final ApiClient client;

  Map<String, dynamic> _datos(dynamic json) =>
      (json is Map && json['datos'] is Map) ? Map<String, dynamic>.from(json['datos'] as Map) : {};

  // ---------- Autenticación ----------

  /// Paso 1. Lanza ApiException 409 con detalles.error = SESION_ACTIVA si hay otra sesión abierta.
  Future<Desafio2fa> login(String correo, String password,
      {required String plataforma, bool cerrarSesionAnterior = false}) async {
    final json = await client.post('/auth/login', {
      'correo': correo,
      'password': password,
      'plataforma': plataforma,
      'cerrarSesionAnterior': cerrarSesionAnterior,
    });
    return Desafio2fa.fromJson(Map<String, dynamic>.from(json as Map));
  }

  /// Paso 2. El código se valida en el servidor; devuelve el JWT.
  Future<Usuario> verificar2fa(String desafioId, String codigo) async {
    final json = await client.post('/auth/verificar-2fa', {'desafioId': desafioId, 'codigo': codigo});
    return Usuario.fromJson(Map<String, dynamic>.from(json as Map));
  }

  Future<void> logout() => client.post('/auth/logout');

  /// Alta pública de cliente: crea cliente, usuario CLIENTE y su cuenta. Devuelve el número de cuenta creado.
  Future<String?> registrar(Map<String, dynamic> datos) async {
    final json = await client.post('/clientes', datos);
    final cuentas = _datos(json)['cuentas'];
    if (cuentas is List && cuentas.isNotEmpty && cuentas.first is Map) {
      return '${(cuentas.first as Map)['numeroCuenta'] ?? ''}';
    }
    return null;
  }

  /// false si el correo ya tiene una cuenta (consulta pública previa al registro).
  Future<bool> correoDisponible(String correo) async =>
      _datos(await client.post('/clientes/correo-disponible', {'correo': correo}))['disponible'] != false;

  // ---------- Catálogo de domicilios (SEPOMEX, público) ----------

  List<dynamic> _lista(dynamic json) => (json is Map && json['datos'] is List) ? json['datos'] as List : const [];

  Future<List<Colonia>> coloniasPorCp(String cp) async => _lista(await client.get('/catalogos/codigos-postales/$cp'))
      .whereType<Map<String, dynamic>>()
      .map(Colonia.fromJson)
      .toList();

  Future<List<Ocupacion>>? _ocupaciones;

  /// El catálogo casi no cambia: se pide una sola vez y se reutiliza (incluso mientras sigue en camino).
  /// Si falla o llega vacío no se guarda, para que el siguiente intento vuelva a consultarlo.
  Future<List<Ocupacion>> ocupaciones() => _ocupaciones ??= _pedirOcupaciones();

  Future<List<Ocupacion>> _pedirOcupaciones() async {
    var guardar = false;
    try {
      final lista = _lista(await client.get('/catalogos/ocupaciones'))
          .whereType<Map<String, dynamic>>()
          .map(Ocupacion.fromJson)
          .toList();
      guardar = lista.isNotEmpty;
      return lista;
    } finally {
      if (!guardar) _ocupaciones = null;
    }
  }

  Future<List<String>> estados() async =>
      _lista(await client.get('/catalogos/estados')).map((e) => '$e').toList();

  Future<List<String>> municipios(String estado) async => _lista(
          await client.get('/catalogos/municipios?estado=${Uri.encodeQueryComponent(estado)}'))
      .map((e) => '$e')
      .toList();

  Future<List<Colonia>> colonias(String estado, String municipio) async => _lista(await client.get(
          '/catalogos/colonias?estado=${Uri.encodeQueryComponent(estado)}'
          '&municipio=${Uri.encodeQueryComponent(municipio)}'))
      .whereType<Map<String, dynamic>>()
      .map(Colonia.fromJson)
      .toList();

  // ---------- Catálogo ----------

  Future<List<Producto>> productos() async {
    final json = await client.get('/productos/almacenados');
    final lista = (json is Map ? json['productos'] : null) as List? ?? [];
    return lista.whereType<Map<String, dynamic>>().map(Producto.fromJson).toList();
  }

  // ---------- Cliente y cuentas ----------

  Future<Perfil> perfil(int clienteId) async {
    final json = await client.post('/clientes/buscar', {
      'id': clienteId,
      'incluirDomicilio': false,
      'incluirCuentas': true,
      'incluirUsuario': false,
    });
    final lista = (json is Map ? json['datos'] : null) as List? ?? [];
    if (lista.isEmpty) throw ApiException(404, 'No se encontró tu información de cliente.');
    return Perfil.fromJson(Map<String, dynamic>.from(lista.first as Map));
  }

  /// Expediente completo (domicilio, cuentas y usuario). El cliente solo puede pedir el suyo.
  Future<ClienteDetalle> clienteDetalle(int clienteId) async {
    final lista = await buscarClientes({'id': clienteId});
    if (lista.isEmpty) throw ApiException(404, 'No se encontró la información del cliente.');
    return lista.first;
  }

  /// ADMIN: búsqueda por id, correo, nombre, apellido, CURP, RFC o número de cuenta.
  Future<List<ClienteDetalle>> buscarClientes(Map<String, dynamic> criterios) async {
    final json = await client.post('/clientes/buscar', {
      ...criterios,
      'incluirDomicilio': true,
      'incluirCuentas': true,
      'incluirUsuario': true,
    });
    return ((json is Map ? json['datos'] : null) as List? ?? [])
        .whereType<Map<String, dynamic>>()
        .map(ClienteDetalle.new)
        .toList();
  }

  /// Actualiza el expediente (PUT /clientes). El backend vuelve a validar todo, incluido el domicilio.
  Future<void> actualizarCliente(Map<String, dynamic> datos) => client.put('/clientes', datos);

  Future<void> cambiarPassword(int usuarioId, String actual, String nueva) => client.put(
      '/usuarios/password', {'id': usuarioId, 'passwordActual': actual, 'nuevaPassword': nueva});

  // ---------- Recuperación de contraseña (público) ----------

  Future<Desafio2fa> solicitarRecuperacion(String correo) async {
    final json = await client.post('/auth/recuperar/solicitar', {'correo': correo});
    return Desafio2fa.fromJson(Map<String, dynamic>.from(json as Map));
  }

  Future<void> restablecerPassword(String desafioId, String codigo, String nueva) => client.post(
      '/auth/recuperar/restablecer', {'desafioId': desafioId, 'codigo': codigo, 'nuevaPassword': nueva});

  // ---------- ADMIN ----------

  /// Abona saldo a una cuenta; devuelve el saldo nuevo.
  Future<double> abonar(String numeroCuenta, double monto) async {
    final json = await client.post('/cuentas/abono', {'numeroCuenta': numeroCuenta, 'monto': monto});
    final saldo = _datos(json)['saldo'];
    return saldo is num ? saldo.toDouble() : double.tryParse('$saldo') ?? 0;
  }

  Future<void> darDeBajaCliente(int clienteId) => client.delete('/clientes', {'id': clienteId});

  Future<List<CompraPendiente>> comprasPendientes() async {
    final json = await client.post('/pagos/conciliacion/pendientes');
    return ((json is Map ? json['datos'] : null) as List? ?? [])
        .whereType<Map<String, dynamic>>()
        .map(CompraPendiente.new)
        .toList();
  }

  /// Consulta con GestoPago (confirmTx) todas las pendientes; devuelve cuántas procesó.
  Future<int> ejecutarConciliacion() async {
    final n = _datos(await client.post('/pagos/conciliacion/ejecutar'))['transaccionesProcesadas'];
    return n is num ? n.toInt() : 0;
  }

  /// Resolución manual: CONFIRMAR (se considera exitosa) o REVERTIR (se devuelve el saldo).
  Future<String> resolverPendiente(int idTransaccion, String accion, String observacion) async {
    final json = await client.post('/pagos/conciliacion/resolver',
        {'idTransaccion': idTransaccion, 'accion': accion, 'observacion': observacion});
    return '${_datos(json)['resultado'] ?? ''}';
  }

  Future<void> establecerPin(String numeroCuenta, String pinNuevo, {String? pinActual, String? autorizacionId}) =>
      client.post('/cuentas/pin', {
        'numeroCuenta': numeroCuenta,
        'pinNuevo': pinNuevo,
        if (pinActual != null && pinActual.isNotEmpty) 'pinActual': pinActual,
        'autorizacionId': ?autorizacionId,
      });

  /// "Olvidé mi PIN": el backend envía un PIN temporal al correo del titular.
  Future<void> olvidePin(String numeroCuenta) => client.post('/cuentas/pin/olvide', {'numeroCuenta': numeroCuenta});

  /// Cambio de PIN, paso 1: valida el PIN actual y envía un código al correo.
  Future<Desafio2fa> iniciarCambioPin(String numeroCuenta, String pinActual) async {
    final json = await client.post('/cuentas/pin/cambio/iniciar', {'numeroCuenta': numeroCuenta, 'pinActual': pinActual});
    return Desafio2fa.fromJson(Map<String, dynamic>.from(json as Map));
  }

  /// Cambio de PIN, paso 2: valida el código y devuelve la autorización para fijar el PIN nuevo.
  Future<String> verificarCambioPin(String numeroCuenta, String desafioId, String codigo) async {
    final json = await client.post('/cuentas/pin/cambio/verificar',
        {'numeroCuenta': numeroCuenta, 'desafioId': desafioId, 'codigo': codigo});
    return '${_datos(json)['autorizacionId'] ?? ''}';
  }

  // ---------- Compras ----------

  /// Llave única por intento de compra: si la red falla y se reintenta con la misma, no se cobra dos veces.
  static String nuevaIdempotencyKey() {
    final r = Random.secure();
    return List.generate(32, (_) => r.nextInt(16).toRadixString(16)).join();
  }

  Future<ResultadoPago> pagar({
    required String numeroCuenta,
    required String pin,
    required double monto,
    required String telefonoReferencia,
    required Producto producto,
    required String idempotencyKey,
  }) async {
    final json = await client.post(
      '/pagos/servicio',
      {
        'numeroCuenta': numeroCuenta,
        'pin': pin,
        'monto': monto,
        'telefonoReferencia': telefonoReferencia,
        'idServicio': producto.idServicio,
        'idProducto': producto.idProducto,
        'tipoFront': producto.tipoFront,
      },
      {'Idempotency-Key': idempotencyKey},
      const Duration(seconds: 110), // despertar el servidor + proveedor
    );
    return ResultadoPago.fromJson(_datos(json));
  }

  /// Estado actual de una compra (para resolver las que quedaron pendientes).
  Future<(EstadoCompra, String)> estadoCompra(int idTransaccion) async {
    final json = await client.post('/pagos/estado', {'idTransaccion': idTransaccion});
    final d = _datos(json);
    return (estadoCompraDe(d['estadoCompra'] as String?), '${d['mensaje'] ?? ''}');
  }

  /// [estado]: EXITOSA, RECHAZADA o PENDIENTE (null = todas). Fechas por día, ambos extremos incluidos.
  Future<Pagina<Compra>> historial({
    int pagina = 0,
    int tamano = 20,
    String? estado,
    DateTime? desde,
    DateTime? hasta,
  }) async {
    String dia(DateTime d) =>
        '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';
    final json = await client.post('/pagos/historial', {
      'pagina': pagina,
      'tamano': tamano,
      'estado': ?estado,
      if (desde != null) 'fechaInicio': dia(desde),
      if (hasta != null) 'fechaFin': dia(hasta),
    });
    final d = _datos(json);
    final contenido = (d['contenido'] as List? ?? [])
        .whereType<Map<String, dynamic>>()
        .map(Compra.fromJson)
        .toList();
    return Pagina(contenido, (d['pagina'] as num?)?.toInt() ?? pagina,
        (d['totalPaginas'] as num?)?.toInt() ?? 1, (d['totalElementos'] as num?)?.toInt() ?? 0);
  }

  Future<Compra> detalleCompra(int idTransaccion) async {
    final json = await client.post('/pagos/historial/detalle', {'idTransaccion': idTransaccion});
    return Compra.fromJson(_datos(json));
  }
}
