"""G3, G4 et copies locales : consommateurs RabbitMQ. Une file durable, sa file d'erreurs .dlq, trois essais par message."""
import asyncio
import json
import logging
import uuid

import aio_pika

log = logging.getLogger("events")
EXCHANGE = "campusride.events"
QUEUE = "recommendation.events.v1"

HANDLERS = {
    "user.registered.v1": ("UserRegistered", "registered"),
    "review.profile.updated.v1": ("ReviewProfileUpdated", "account"),
    "review.reputation.updated.v1": ("ReputationUpdated", "reputation"),
    "vehicle.verified.v1": ("VehicleVerified", "vehicle"),
    "vehicle.rejected.v1": ("VehicleRejected", "vehicle"),
    "ride.published.v1": ("RidePublished", "ride"),
    "ride.cancelled.v1": ("RideCancelled", "ride"),
    "ride.completed.v1": ("RideCompleted", "ride"),
    "booking.confirmed.v1": ("BookingConfirmed", "booking"),
    "booking.cancelled.v1": ("BookingCancelled", "booking"),
    "booking.completed.v1": ("BookingCompleted", "booking"),
}


async def apply(store, key: str, body: bytes):
    """Leve une exception si le message n'est pas conforme : il finit alors dans la file .dlq."""
    expected, action = HANDLERS[key]
    event = json.loads(body)
    if event.get("type") != expected or event.get("version") != 1:
        raise ValueError(f"Enveloppe inattendue pour {key}")
    uuid.UUID(event["eventId"])
    await getattr(store, action)(event)


async def on_message(store, message, attempts=3, pause=1.0):
    async with message.process(requeue=False):  # une exception envoie le message dans .dlq
        for attempt in range(1, attempts + 1):
            try:
                await apply(store, message.routing_key, message.body)
                log.info("Evenement traite : %s", message.routing_key)
                return
            except (KeyError, TypeError, ValueError):
                log.error("Evenement invalide : %s", message.routing_key)
                raise
            except Exception:
                if attempt == attempts:
                    raise
                await asyncio.sleep(pause * attempt)


async def connect(url: str, store):
    """Reconnexion automatique, y compris si RabbitMQ n'est pas encore pret au demarrage."""
    while True:
        try:
            connection = await aio_pika.connect_robust(url)
            break
        except (OSError, aio_pika.exceptions.AMQPError):
            log.warning("RabbitMQ injoignable, nouvel essai dans 5 s")
            await asyncio.sleep(5)
    channel = await connection.channel()
    await channel.set_qos(prefetch_count=20)
    exchange = await channel.declare_exchange(EXCHANGE, aio_pika.ExchangeType.TOPIC, durable=True)
    dead = await channel.declare_exchange(QUEUE + ".dlx", aio_pika.ExchangeType.DIRECT, durable=True)
    errors = await channel.declare_queue(QUEUE + ".dlq", durable=True)
    await errors.bind(dead, QUEUE + ".dlq")
    queue = await channel.declare_queue(QUEUE, durable=True, arguments={
        "x-dead-letter-exchange": QUEUE + ".dlx", "x-dead-letter-routing-key": QUEUE + ".dlq"})
    for key in HANDLERS:
        await queue.bind(exchange, key)
    await queue.consume(lambda message: on_message(store, message))
    return connection
