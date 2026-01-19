package cc.blockchain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;

import es.upm.aedlib.map.HashTableMap;
import es.upm.aedlib.map.Map;
import es.upm.babel.cclib.Monitor;

public class BlockchainMonitor implements Blockchain {

	/* Clase para la Indexacion de clientes, condicion CPRE transferir y alertarMax */
	/* Peticiones aplazadas */

	class PetAplazada {
		// Valores que causan el bloqueo en la CPRE
		public String priv; // Identificador privado de la cuenta
		public int v; // Valor de la transferencia o umbral maximo
		public Monitor.Cond cond; // Condicion asociada a la peticion aplazada

		public PetAplazada(String priv, int v, Monitor m) {
			this.priv = priv;
			this.v = v;
			cond = m.newCond();
		}
	}

	private Monitor mutex; 
	private Collection<PetAplazada> peticionesTransferencia; // Cola de peticiones de transferencia aplazadas
	private Collection <PetAplazada> peticionesAlerta; // Cola de peticiones de alerta aplazadas

	private Map<String, Integer> cuentas; // Mapa para almacenar las cuentas y sus saldos
	private Map<String, String> identidades; // Mapa para almacenar identificadores publicos y los privados asociados

	public BlockchainMonitor() {
		mutex = new Monitor();

		peticionesTransferencia = new ArrayList<PetAplazada>();
		peticionesAlerta = new ArrayList<PetAplazada>();
		cuentas = new HashTableMap<String, Integer>();
		identidades = new HashTableMap<String, String>();
	}

	/**
	 * Ordena la creacion de una cuenta cuyo saldo inicial es v.
	 * @param idPrivado identidad privada de la cuenta
	 * @param idPublico identidad publica de la cuenta
	 * @param v saldo inicial
	 * @throws IllegalArgumentException si v < 0, o si idPrivado o idPublico identifican
	 * cuentas ya creadas.
	 */
	public void crear(String idPrivado, String idPublico, int v) {
		mutex.enter();
		try {
			/* Condiciones de la PRE */
			if(v < 0) throw new IllegalArgumentException("Saldo inicial menor que cero");	
			if(identidades.containsKey(idPublico)) throw new IllegalArgumentException("idPublico ya existente");
			if(cuentas.containsKey(idPrivado)) throw new IllegalArgumentException("idPrivado ya existente");
			/* POST */
			identidades.put(idPublico, idPrivado);
			cuentas.put(idPrivado, v);
		} finally {
			mutex.leave();
		}
	}

	/**
	 * Un orden de transferir un determinado valor v desde
	 * una cuenta origen a otra cuenta destino.
	 * @param idPrivado la identidad privada de la cuenta origen
	 * @param idPublico la identidad publica de la cuenta destino
	 * @param v valor a transferir
	 * @throws IllegalArgumentException si v <= 0 o si idPrivado y idPublico identifica 
	 * la misma cuenta o si idPrivado y idPublico no identifican cuentas creadas
	 *
	 */
	public void transferir(String idPrivado, String idPublico, int v) {
		mutex.enter();
		boolean encontrado = false; // Flag para indicar si se encuentra una transferencia aplazada para la cuenta
		try {
			if (v <= 0) throw new IllegalArgumentException("Valor menor o igual a cero");
			if (!identidades.containsKey(idPublico)) throw new IllegalArgumentException("Identificador de la cuenta destino no existe");
			if (!cuentas.containsKey(idPrivado)) throw new IllegalArgumentException("Identificador de la cuenta origen no existe");
			if (idPrivado.equals(identidades.get(idPublico))) throw new IllegalArgumentException("idPrivado e idPublico identifican la misma cuenta!");

			// CPRE: Verificar si el saldo es insuficiente, comprobar si la cuenta con 
			// idPrivado se encuentra actualmente con alguna transferencia en espera y 
			// bloquear si es necesario
			Iterator<PetAplazada> itComprueba = peticionesTransferencia.iterator();
			while(itComprueba.hasNext() && !encontrado) {
				PetAplazada pTransferencia = itComprueba.next();
				if(pTransferencia.priv.equals(idPrivado)) encontrado = true; // Verifica si existe una transferencia aplazada para esta cuenta
			}
			if (cuentas.get(idPrivado) < v || encontrado) {
				PetAplazada pet = new PetAplazada(idPrivado, v, mutex);
				peticionesTransferencia.add(pet);
				pet.cond.await(); // Bloquear la operación si el saldo es insuficiente
			}

			// Se cumple la CPRE

			// Actualizar el saldo de la cuenta origen
			cuentas.put(idPrivado, cuentas.get(idPrivado) - v);
			// Actualizar el saldo de la cuenta destino
			cuentas.put(identidades.get(idPublico), cuentas.get(identidades.get(idPublico)) + v);

			// Señalar a los procesos esperando en alertarMax si el saldo de la cuenta destino supera el umbral
			String cuentaDestinoId = identidades.get(idPublico);
			int saldoDestino = cuentas.get(cuentaDestinoId);
			Iterator<PetAplazada> iterator = peticionesAlerta.iterator();
			while (iterator.hasNext()) {
				PetAplazada pAlerta = iterator.next();
				if (pAlerta.priv.equals(cuentaDestinoId) && saldoDestino > pAlerta.v) {
					iterator.remove();
					pAlerta.cond.signal();
				}
			}
			// Llamar a desbloquear() para verificar transferencias pendientes
			desbloquear();
		} finally {
			mutex.leave();
		}
	}

	/**
	 * Una pregunta sobre el saldo de una cuenta
	 * @param idPrivado la identidad privada de la cuenta
	 * @return saldo disponible en la cuenta
	 * @throws IllegalArgumentException si idPrivado no identifica una cuenta
	 */
	public int disponible(String idPrivado) {
		/* PRE */
		mutex.enter();
		try {
			if(!cuentas.containsKey(idPrivado)) throw new IllegalArgumentException("Cuenta no encontrada!");
			int valor = cuentas.get(idPrivado);  // Obtención del saldo de la cuenta
			return valor; // Devolución del saldo
		} finally {
			mutex.leave();
		}
	}

	/**
	 * Un avisador establece una alerta para una cuenta. La operación
	 * termina cuando el saldo de la cuenta c sube por enicima de m.
	 * @param idPrivado la identidad privada de la cuenta
	 * @param m saldo maximo
	 * @throws IllegalArgumentException si m < 0 o si idPrivado no identifica una cuenta
	 */
	public void alertarMax(String idPrivado, int m) {
		mutex.enter();
		try {
			/* PRE */
			if(!cuentas.containsKey(idPrivado)) throw new IllegalArgumentException("Cuenta con idPrivado no encontrada");
			if(m < 0) throw new IllegalArgumentException("m menor que cero");
			/* CPRE */
			int saldo = cuentas.get(idPrivado); // Obtencion del saldo actual de la cuenta
			if(saldo <= m) { // Si el saldo actual es menor o igual al umbral maximo, peticion aplazada
				PetAplazada pet = new PetAplazada(idPrivado,m,mutex);
				peticionesAlerta.add(pet);
				pet.cond.await();
			} else {
				Iterator<PetAplazada> it = peticionesAlerta.iterator();
				while (it.hasNext()) {
					PetAplazada p = it.next();
					if (p.priv.equals(idPrivado) && p.v <= m) { // Si la petición pertenece a la cuenta actual y su umbral es menor o igual a m
						it.remove(); 
						p.cond.signal();
					}
				}
			}
			System.out.println("[ALERTA]: El saldo de la cuenta con id " + idPrivado + " es mayor a " + m + ".\n");
		} finally {
			mutex.leave();
		}
	}

	/* Método que comprueba si hay transferencias pendientes y las realiza si el saldo es suficiente */

	public void desbloquear() {
		mutex.enter();
		try {
			Iterator<PetAplazada> it = peticionesTransferencia.iterator();
			String claveAnterior = ""; 
			String claveActual;
			while (it.hasNext()) {
				PetAplazada p = it.next();
				claveActual = p.priv;
				if(claveAnterior.equals(claveActual)) {
					claveAnterior = claveActual;  
					continue; 
					// Siguiente iteracion del while, salta el resto del codigo
				}
				// Desbloquear solo si el saldo es suficiente
				if (cuentas.containsKey(claveActual) && cuentas.get(claveActual) >= p.v) {
					it.remove(); // Eliminar la petición de la cola
					p.cond.signal(); // Desbloquear la operación
					break; // Salir del bucle después de desbloquear una transferencia
				}
				// Actualizar claveAnterior
				claveAnterior = claveActual;  
			}
		} finally { 
			mutex.leave();
		}
	}

}