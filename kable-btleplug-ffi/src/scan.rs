use crate::cancellation_handle::CancellationHandle;
use crate::peripheral_properties::PeripheralProperties;
use btleplug::api::{Central, CentralEvent, CentralState, Peripheral, ScanFilter};
use btleplug::platform::{Adapter, PeripheralId};
use std::sync::Arc;
use tokio_stream::StreamExt;
use tokio_util::sync::CancellationToken;

#[uniffi::export(callback_interface)]
#[async_trait::async_trait]
pub trait ScanCallback: Send + Sync {
    async fn update(&self, peripheral: PeripheralProperties);
}

#[uniffi::export(async_runtime = "tokio")]
pub async fn scan(callbacks: Box<dyn ScanCallback>) -> CancellationHandle {
    let token = CancellationToken::new();
    let handle = CancellationHandle::from_token(token.clone());

    let adapter = crate::get_adapter().await;
    let mut events = adapter.events().await.unwrap();
    adapter.start_scan(ScanFilter::default()).await.unwrap();
    std::thread::spawn(move || {
        let rt = tokio::runtime::Builder::new_current_thread()
            .enable_all()
            .build()
            .unwrap();

        rt.block_on(async move {
            #[cfg(target_os = "linux")]
            let mut last_emitted = std::collections::HashMap::new();
            loop {
                tokio::select! {
                    _ = token.cancelled() => {
                        // May fail if the adapter is powered off (e.g. computer went to sleep);
                        // ignore, as scanning has already stopped in that case.
                        let _ = adapter.stop_scan().await;
                        break;
                    },
                    Some(event) = events.next() => match event {
                        CentralEvent::DeviceDiscovered(id) =>
                            handle_event(&adapter, &*callbacks, id).await,
                        CentralEvent::DeviceUpdated(id) =>
                            handle_event(&adapter, &*callbacks, id).await,
                        // btleplug's BlueZ backend never emits `DeviceUpdated`: a known device's
                        // later advertisements arrive only as one event per changed property.
                        // `ServicesAdvertisement` is left out because BlueZ also changes `UUIDs`
                        // on GATT service resolution.
                        #[cfg(target_os = "linux")]
                        CentralEvent::RssiUpdate { id, .. }
                        | CentralEvent::ManufacturerDataAdvertisement { id, .. }
                        | CentralEvent::ServiceDataAdvertisement { id, .. } =>
                            handle_update(&adapter, &*callbacks, &mut last_emitted, id).await,
                        // The system stops scanning when the adapter powers off (e.g. computer
                        // goes to sleep or Bluetooth is toggled off) and does not resume it when
                        // the adapter powers back on. Restart scanning so that this scan resumes
                        // emitting advertisements: https://github.com/JuulLabs/kable/issues/1152
                        CentralEvent::StateUpdate(CentralState::PoweredOn) => {
                            let _ = adapter.start_scan(ScanFilter::default()).await;
                        }
                        _ => {}
                    }
                }
            }
        });
    });
    handle
}

async fn handle_event(adapter: &Adapter, callbacks: &dyn ScanCallback, id: PeripheralId) {
    if let Some(properties) = read_properties(adapter, id).await {
        callbacks.update(properties).await;
    }
}

/// One BlueZ signal can carry several changed properties, each arriving as its own event, and
/// every one re-reads the same state: emit only when the properties differ from the last emission.
#[cfg(target_os = "linux")]
async fn handle_update(
    adapter: &Adapter,
    callbacks: &dyn ScanCallback,
    last_emitted: &mut std::collections::HashMap<PeripheralId, PeripheralProperties>,
    id: PeripheralId,
) {
    let Some(properties) = read_properties(adapter, id.clone()).await else {
        return;
    };
    if last_emitted.get(&id) == Some(&properties) {
        return;
    }
    last_emitted.insert(id, properties.clone());
    callbacks.update(properties).await;
}

async fn read_properties(adapter: &Adapter, id: PeripheralId) -> Option<PeripheralProperties> {
    // The peripheral (or its properties) may no longer be available (e.g. the adapter powered off
    // after the event was emitted, clearing the adapter's peripherals). Skip the event rather than
    // panicking (which would break the scan's event loop).
    let peripheral = adapter.peripheral(&id).await.ok()?;
    let properties = peripheral.properties().await.ok()??;
    Some(PeripheralProperties::new(Arc::new(id.into()), properties))
}
