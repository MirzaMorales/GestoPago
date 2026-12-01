import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:gestopago_app/api/api_client.dart';
import 'package:gestopago_app/screens/auth/auth_common.dart';
import 'package:gestopago_app/screens/welcome_screen.dart';
import 'package:gestopago_app/state/session.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:intl/date_symbol_data_local.dart';

/// Monta el flujo de autenticación tal como aparece dentro del modal / pantalla.
Widget _app(Session s, ModoAuth modo) => MaterialApp(
      home: Scaffold(
        body: SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: FlujoAuth(session: s, inicial: modo),
        ),
      ),
    );

/// Llena los pasos 1 y 2 con datos válidos para llegar al de contacto.
Future<void> _hastaContacto(WidgetTester tester) async {
  Finder campo(String etiqueta) => find.widgetWithText(TextFormField, etiqueta);
  Future<void> elegir(String lista, String opcion) async {
    await tester.tap(find.text(lista));
    await tester.pumpAndSettle();
    await tester.tap(find.text(opcion).last);
    await tester.pumpAndSettle();
  }

  final fecha = '${((DateTime.now().year - 25) % 100).toString().padLeft(2, '0')}0101';
  await tester.tap(campo('Fecha de nacimiento'));
  await tester.pumpAndSettle();
  await tester.tap(find.text('OK').evaluate().isNotEmpty ? find.text('OK') : find.text('ACEPTAR'));
  await tester.pumpAndSettle();
  await elegir('Sexo', 'Femenino');
  await elegir('Estado civil', 'Soltero(a)');
  for (final d in {
    'Nombre': 'Ana',
    'Apellido paterno': 'López',
    'Apellido materno': 'Ruiz',
    'CURP': 'LORA${fecha}MDFPZNA1',
    'RFC': 'LORA${fecha}AB1',
  }.entries) {
    await tester.enterText(campo(d.key), d.value);
  }
  await tester.tap(find.text('Continuar'));
  await tester.pumpAndSettle();
  await tester.enterText(find.widgetWithText(TextField, 'Código postal'), '37700');
  await tester.pumpAndSettle();
  await tester.enterText(campo('Calle'), 'Reforma');
  await tester.enterText(campo('Número exterior'), '16');
  await tester.tap(find.text('Continuar'));
  await tester.pumpAndSettle();
}

void main() {
  setUpAll(() => initializeDateFormatting('es_MX'));

  testWidgets('login valida campos vacíos sin llamar al servidor', (tester) async {
    await tester.pumpWidget(_app(Session(), ModoAuth.login));
    await tester.tap(find.text('Iniciar sesión'));
    await tester.pump();
    expect(find.text('Escribe tu correo'), findsOneWidget);
    expect(find.text('Escribe tu contraseña'), findsOneWidget);
  });

  testWidgets('desde login se cambia a crear cuenta y se regresa', (tester) async {
    await tester.binding.setSurfaceSize(const Size(900, 1400));
    await tester.pumpWidget(_app(Session(), ModoAuth.login));
    await tester.tap(find.text('Crear cuenta'));
    await tester.pumpAndSettle();
    expect(find.text('Crea tu cuenta'), findsOneWidget);
    expect(find.text('Paso 1 de 4 · Datos personales'), findsOneWidget);

    await tester.tap(find.text('Ya tengo cuenta'));
    await tester.pumpAndSettle();
    expect(find.text('Bienvenido de nuevo'), findsOneWidget);
  });

  testWidgets('registro no avanza con datos inválidos y avanza con datos válidos', (tester) async {
    await tester.binding.setSurfaceSize(const Size(900, 1600));
    await tester.pumpWidget(_app(Session(), ModoAuth.registro));

    await tester.tap(find.text('Continuar'));
    await tester.pump();
    expect(find.text('Paso 1 de 4 · Datos personales'), findsOneWidget);
    expect(find.text('Este dato es obligatorio'), findsWidgets);
    expect(find.text('Selecciona tu fecha de nacimiento'), findsOneWidget);

    Finder campo(String etiqueta) => find.widgetWithText(TextFormField, etiqueta);
    await tester.enterText(campo('Nombre'), 'Ana');
    await tester.enterText(campo('Apellido paterno'), 'López');
    await tester.enterText(campo('Apellido materno'), 'Ruiz');
    // El calendario propone el 1 de enero de (año actual - 25): la CURP y el RFC deben llevar esa fecha.
    final fecha = '${((DateTime.now().year - 25) % 100).toString().padLeft(2, '0')}0101';
    await tester.enterText(campo('CURP'), 'LORA${fecha}MDFPZNA1');
    await tester.enterText(campo('RFC'), 'LORA${fecha}AB1');

    // CURP incompleta bloquea el avance
    await tester.enterText(campo('CURP'), 'MAL');
    await tester.tap(find.text('Continuar'));
    await tester.pump();
    expect(find.text('La CURP tiene 18 caracteres (faltan 15)'), findsOneWidget);
    await tester.enterText(campo('CURP'), 'LORA${fecha}MDFPZNA1');

    // Fecha de nacimiento por el selector
    await tester.tap(campo('Fecha de nacimiento'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK').evaluate().isNotEmpty ? find.text('OK') : find.text('ACEPTAR'));
    await tester.pumpAndSettle();

    // Sexo y estado civil
    await tester.tap(find.text('Sexo'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Femenino').last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Estado civil'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Soltero(a)').last);
    await tester.pumpAndSettle();

    await tester.tap(find.text('Continuar'));
    await tester.pumpAndSettle();
    expect(find.text('Paso 2 de 4 · Domicilio'), findsOneWidget);
    // Los datos del paso anterior se conservan al regresar
    await tester.tap(find.text('Atrás'));
    await tester.pumpAndSettle();
    expect(find.text('Ana'), findsOneWidget);
  });

  testWidgets('registro: los 4 pasos van en orden y los datos de empleo van con el contacto', (tester) async {
    await tester.binding.setSurfaceSize(const Size(900, 1800));
    final rutas = <String>[];
    final servidor = MockClient((req) async {
      rutas.add(req.url.path);
      final datos = req.url.path == '/catalogos/ocupaciones'
          ? [{'nombre': 'Comerciante', 'grupo': 'Comercio'}]
          : [{'codigoPostal': '37700', 'colonia': 'Centro', 'municipio': 'San Miguel de Allende', 'estado': 'Guanajuato'}];
      return http.Response(jsonEncode({'datos': datos}), 200,
          headers: {'content-type': 'application/json; charset=utf-8'});
    });
    await tester.pumpWidget(_app(Session(client: ApiClient(httpClient: servidor)), ModoAuth.registro));
    await tester.pumpAndSettle();
    expect(rutas, ['/catalogos/ocupaciones'], reason: 'el catálogo se adelanta al abrir el registro');

    Finder campo(String etiqueta) => find.widgetWithText(TextFormField, etiqueta);
    Future<void> escribir(Map<String, String> datos) async {
      for (final d in datos.entries) {
        await tester.enterText(campo(d.key), d.value);
      }
    }

    Future<void> elegir(String lista, String opcion) async {
      await tester.tap(find.text(lista));
      await tester.pumpAndSettle();
      await tester.tap(find.text(opcion).last);
      await tester.pumpAndSettle();
    }

    Future<void> continuar() async {
      await tester.tap(find.text('Continuar'));
      await tester.pumpAndSettle();
    }

    final fecha = '${((DateTime.now().year - 25) % 100).toString().padLeft(2, '0')}0101';
    await tester.tap(campo('Fecha de nacimiento'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK').evaluate().isNotEmpty ? find.text('OK') : find.text('ACEPTAR'));
    await tester.pumpAndSettle();
    await elegir('Sexo', 'Femenino');
    await elegir('Estado civil', 'Soltero(a)');
    await escribir({
      'Nombre': 'Ana',
      'Apellido paterno': 'López',
      'Apellido materno': 'Ruiz',
      'CURP': 'LORA${fecha}MDFPZNA1',
      'RFC': 'LORA${fecha}AB1',
    });
    await continuar();

    expect(find.text('Paso 2 de 4 · Domicilio'), findsOneWidget);
    expect(find.text('Este dato es obligatorio'), findsNothing);
    await tester.enterText(find.widgetWithText(TextField, 'Código postal'), '37700');
    await tester.pumpAndSettle();
    await escribir({'Calle': 'Reforma', 'Número exterior': '16'});
    await continuar();

    expect(find.text('Paso 3 de 4 · Contacto'), findsOneWidget);
    expect(campo('Empresa'), findsOneWidget);
    expect(campo('Ingreso mensual'), findsOneWidget);
    expect(campo('Contraseña'), findsNothing);
    expect(find.byType(LinearProgressIndicator), findsNothing);
    await escribir({'Correo electrónico': 'ana@example.com', 'Teléfono móvil': '5512345678'});
    await tester.enterText(campo('Empresa'), 'AC');
    await tester.pumpAndSettle();
    expect(find.text('La empresa debe tener al menos 3 caracteres'), findsOneWidget);
    expect(find.text('Este dato es obligatorio'), findsNothing);
    expect(find.text('Elige una ocupación de la lista'), findsNothing);

    await escribir({'Empresa': 'ACME', 'Ingreso mensual': '15000'});
    await tester.tap(find.widgetWithText(DropdownMenu<String>, 'Ocupación'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Comerciante').last);
    await tester.pumpAndSettle();
    await continuar();

    expect(find.text('Paso 4 de 4 · Acceso'), findsOneWidget);
    expect(campo('Contraseña'), findsOneWidget);
    expect(campo('Empresa'), findsNothing);
    expect(rutas.where((r) => r == '/catalogos/ocupaciones'), hasLength(1));
  });

  testWidgets('registro: un correo con cuenta se marca en su campo y no deja avanzar', (tester) async {
    await tester.binding.setSurfaceSize(const Size(900, 1800));
    final consultas = <String>[];
    final servidor = MockClient((req) async {
      Object datos = <Object>[];
      if (req.url.path == '/clientes/correo-disponible') {
        final correo = (jsonDecode(req.body) as Map)['correo'] as String;
        consultas.add(correo);
        datos = {'disponible': correo != 'repetido@example.com'};
      } else if (req.url.path == '/catalogos/ocupaciones') {
        datos = [{'nombre': 'Comerciante', 'grupo': 'Comercio'}];
      } else if (req.url.path.startsWith('/catalogos/codigos-postales')) {
        datos = [{'codigoPostal': '37700', 'colonia': 'Centro', 'municipio': 'San Miguel de Allende', 'estado': 'Guanajuato'}];
      }
      return http.Response(jsonEncode({'datos': datos}), 200,
          headers: {'content-type': 'application/json; charset=utf-8'});
    });
    await tester.pumpWidget(_app(Session(client: ApiClient(httpClient: servidor)), ModoAuth.registro));
    await tester.pumpAndSettle();
    await _hastaContacto(tester);

    Finder campo(String etiqueta) => find.widgetWithText(TextFormField, etiqueta);
    await tester.enterText(campo('Correo electrónico'), 'Repetido@example.com');
    await tester.enterText(campo('Teléfono móvil'), '5512345678'); // al salir del correo se consulta
    await tester.pumpAndSettle();
    expect(find.text('Este correo ya tiene una cuenta'), findsOneWidget);
    expect(consultas, ['repetido@example.com']);

    await tester.enterText(campo('Empresa'), 'ACME');
    await tester.enterText(campo('Ingreso mensual'), '15000');
    await tester.tap(find.widgetWithText(DropdownMenu<String>, 'Ocupación'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Comerciante').last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Continuar'));
    await tester.pumpAndSettle();
    expect(find.text('Paso 3 de 4 · Contacto'), findsOneWidget);
    expect(consultas, hasLength(1), reason: 'el mismo correo no se vuelve a consultar');

    await tester.enterText(campo('Correo electrónico'), 'nuevo@example.com');
    await tester.pumpAndSettle();
    expect(find.text('Este correo ya tiene una cuenta'), findsNothing);
    await tester.tap(find.text('Continuar'));
    await tester.pumpAndSettle();
    expect(find.text('Paso 4 de 4 · Acceso'), findsOneWidget);
    expect(consultas.last, 'nuevo@example.com');
  });

  testWidgets('las reglas de contraseña no aparecen antes del paso de acceso', (tester) async {
    await tester.binding.setSurfaceSize(const Size(900, 1600));
    await tester.pumpWidget(_app(Session(), ModoAuth.registro));
    expect(find.text('Mínimo 8 caracteres'), findsNothing);
  });

  testWidgets('bienvenida móvil muestra solo las dos opciones y abre el registro', (tester) async {
    await tester.binding.setSurfaceSize(const Size(400, 860));
    await tester.pumpWidget(MaterialApp(home: WelcomeScreen(session: Session())));
    expect(find.text('Iniciar sesión'), findsOneWidget);
    expect(find.text('Soy nuevo, crear cuenta'), findsOneWidget);
    expect(find.text('Todo lo que necesitas para pagar'), findsNothing); // sin landing en móvil

    await tester.tap(find.text('Soy nuevo, crear cuenta'));
    await tester.pumpAndSettle();
    expect(find.text('Crea tu cuenta'), findsOneWidget);
  });

  testWidgets('los campos del registro no dejan escribir HTML ni scripts', (tester) async {
    await tester.binding.setSurfaceSize(const Size(900, 1600));
    await tester.pumpWidget(_app(Session(), ModoAuth.registro));

    Finder campo(String etiqueta) => find.widgetWithText(TextFormField, etiqueta);
    await tester.enterText(campo('Nombre'), '<script>Ana</script>');
    await tester.enterText(campo('CURP'), '<img src=x>');
    await tester.pump();

    expect(find.text('scriptAnascript'), findsOneWidget);
    expect(find.textContaining('<'), findsNothing);
    expect(find.textContaining('>'), findsNothing);
  });
}
