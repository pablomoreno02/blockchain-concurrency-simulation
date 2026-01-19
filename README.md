# Concurrent Blockchain Simulation (Java)

## Descripción
Este proyecto es una simulación de un sistema de gestión de cuentas bancarias concurrente, diseñado para explorar y comparar dos paradigmas fundamentales de la programación concurrente en Java:
1. Memoria Compartida: Utilizando Monitores (mutex y variables de condición).
2. Paso de Mensajes (CSP): Utilizando la librería JCSP (Communicating Sequential Processes).

El objetivo principal fue resolver problemas clásicos de concurrencia como la exclusión mutua, la inanición  y la equidad en un entorno con múltiples hilos compitiendo por recursos.

## Características
* Integridad de Datos: Garantiza saldos consistentes ante accesos simultáneos.
* Gestión de Bloqueos: Implementa esperas pasivas cuando una cuenta no tiene saldo suficiente para una transferencia.
* Equidad: Respeta el orden de llegada (FIFO) de las peticiones por cuenta, evitando que transferencias pequeñas "adelanten" a transferencias grandes pendientes.
* Sistema de Alertas: Funcionalidad de notificación asíncrona cuando un saldo supera un umbral.

## Tecnologías y Conceptos
* Lenguaje: Java
* Paradigmas: Monitor, CSP (Communicating Sequential Processes)
* Librerías: 
    * JCSP (Para la implementación de canales y procesos).
    * cclib (Librería académica de concurrencia de la UPM).

## Estructura del Proyecto
El núcleo del proyecto define una interfaz Blockchain con dos implementaciones distintas:

1. BlockchainMonitor.java: 
   - Protege el estado compartido mediante un Monitor.
   - Gestiona colas de espera explícitas para transferencias pendientes.
   - Implementa un mecanismo de desbloqueo en cascada inteligente.

2. BlockchainCSP.java: 
   - Modela el sistema como un servidor que recibe peticiones a través de canales.
   - Utiliza una estructura Alternative (Select) para gestionar la entrada de mensajes.
   - Elimina la necesidad de sincronización explícita (synchronized) delegando la seguridad en el paso de mensajes.

## Cómo Ejecutar
*Nota: Este proyecto requiere las librerías `jcsp.jar` y `cclib.jar` en el classpath.*

1. Compilar el código:
   bash
   javac -cp "lib/*:." src/cc/blockchain/*.java
   Ejecutar el simulador:
   java -cp "lib/*:src" cc.blockchain.Simulador